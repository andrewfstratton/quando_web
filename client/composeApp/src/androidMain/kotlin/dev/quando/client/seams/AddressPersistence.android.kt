package dev.quando.client.seams

import android.content.Context

/**
 * Holds the application context required by the Android [AddressPersistence]
 * actual. The app's entry point must call [initAndroidContext] before the
 * Compose UI is composed.
 */
object AndroidContext {
    internal lateinit var applicationContext: Context
}

/** Stores [context]'s application context; called by the app entry point. */
fun initAndroidContext(context: Context) {
    AndroidContext.applicationContext = context.applicationContext
}

/**
 * Android actual for [AddressPersistence] using SharedPreferences.
 *
 * SharedPreferences needs a [Context], so the application context is supplied
 * via [initAndroidContext], which the Android app's entry point calls before
 * composing the UI. The saved address lives in the app's private storage and
 * survives app restarts.
 */
actual class AddressPersistence actual constructor() {
    actual fun getSavedAddress(defaultHost: String, defaultPort: Int): Pair<String, Int> {
        val prefs = AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val host = prefs.getString(KEY_HOST, defaultHost) ?: defaultHost
        val port = prefs.getInt(KEY_PORT, defaultPort)
        return Pair(host, port)
    }

    actual fun saveAddress(host: String, port: Int) {
        AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOST, host)
            .putInt(KEY_PORT, port)
            .apply()
    }

    actual fun loadConnectionHistory(): String {
        val prefs = AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_HISTORY, "") ?: ""
    }

    actual fun saveConnectionHistory(text: String) {
        AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, text)
            .apply()
    }

    actual fun loadEditorState(): String {
        val prefs = AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_EDITOR_STATE, "") ?: ""
    }

    actual fun saveEditorState(text: String) {
        AndroidContext.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EDITOR_STATE, text)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "quando-address"
        const val KEY_HOST = "host"
        const val KEY_PORT = "port"
        const val KEY_HISTORY = "history"
        const val KEY_EDITOR_STATE = "editor_state"
    }
}