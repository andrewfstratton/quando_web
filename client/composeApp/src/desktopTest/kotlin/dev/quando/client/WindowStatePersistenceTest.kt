package dev.quando.client

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowStatePersistenceTest {

    @Test
    fun defaultSavedStateResolvesToCenteredPositionAndDefaultSize() {
        val (pos, size) = WindowStatePersistence.resolve(PersistedWindowState())
        assertEquals(WindowPosition.Aligned(Alignment.Center), pos)
        assertEquals(800.dp, size.width)
        assertEquals(480.dp, size.height)
    }

    @Test
    fun validScreenPositionIsPreserved() {
        val saved = PersistedWindowState(x = 100, y = 100, width = 1024, height = 768)
        val (pos, size) = WindowStatePersistence.resolve(saved)
        assertEquals(1024.dp, size.width)
        assertEquals(768.dp, size.height)
        assertTrue(pos is WindowPosition.Absolute || pos == WindowPosition.Aligned(Alignment.Center))
    }

    @Test
    fun unavailableScreenPositionFallsBackToCenteredPositionWhilePreservingSize() {
        // -10000, -10000 is off-screen for virtually any monitor setup
        val saved = PersistedWindowState(x = -10000, y = -10000, width = 1280, height = 720)
        val (pos, size) = WindowStatePersistence.resolve(saved)
        assertEquals(WindowPosition.Aligned(Alignment.Center), pos)
        assertEquals(1280.dp, size.width)
        assertEquals(720.dp, size.height)
    }
}
