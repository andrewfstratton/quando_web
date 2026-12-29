package dev.quando.client

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.prefs.Preferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedWindowState(
    val x: Int? = null,
    val y: Int? = null,
    val width: Int = 800,
    val height: Int = 480
)

object WindowStatePersistence {
    private val prefs = Preferences.userNodeForPackage(WindowStatePersistence::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): PersistedWindowState {
        val raw = prefs.get("window_state", "")
        if (raw.isBlank()) return PersistedWindowState()
        return try {
            json.decodeFromString(raw)
        } catch (_: Exception) {
            PersistedWindowState()
        }
    }

    fun save(state: PersistedWindowState) {
        try {
            val raw = json.encodeToString(state)
            prefs.put("window_state", raw)
            prefs.flush()
        } catch (_: Exception) {}
    }

    fun resolve(saved: PersistedWindowState): Pair<WindowPosition, DpSize> {
        val size = DpSize(
            saved.width.coerceAtLeast(320).dp,
            saved.height.coerceAtLeast(240).dp
        )

        if (saved.x == null || saved.y == null) {
            return Pair(WindowPosition.Aligned(Alignment.Center), size)
        }

        val savedBounds = Rectangle(saved.x, saved.y, saved.width.coerceAtLeast(320), saved.height.coerceAtLeast(240))
        val screens = try {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
        } catch (_: Exception) {
            emptyArray()
        }

        val isOnAnyScreen = screens.any { screen ->
            screen.defaultConfiguration.bounds.intersects(savedBounds)
        }

        val position = if (isOnAnyScreen) {
            WindowPosition(saved.x.dp, saved.y.dp)
        } else {
            WindowPosition.Aligned(Alignment.Center)
        }

        return Pair(position, size)
    }
}
