package dev.quando.client.seams

import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Contract tests for the desktop [AddressPersistence] actual. The test
 * restores whatever the user had saved so it leaves no trace in the real
 * `java.util.prefs` node.
 */
class AddressPersistenceTest {

    private fun node() = Preferences.userNodeForPackage(AddressPersistence::class.java)

    @Test
    fun savedAddressReadsBackThroughFreshInstance() {
        val prefs = node()
        val originalHost = prefs.get("host", null)
        val originalPort = prefs.getInt("port", ABSENT)

        try {
            AddressPersistence().saveAddress("persist.example", 12345)

            val (host, port) = AddressPersistence().getSavedAddress("fallback", 1)
            assertEquals("persist.example", host)
            assertEquals(12345, port)
        } finally {
            restore(originalHost, originalPort)
        }
    }

    @Test
    fun defaultsReturnedWhenNothingSaved() {
        val prefs = node()
        val originalHost = prefs.get("host", null)
        val originalPort = prefs.getInt("port", ABSENT)

        try {
            prefs.remove("host")
            prefs.remove("port")
            prefs.flush()

            val (host, port) = AddressPersistence().getSavedAddress("127.0.0.1", 80)
            assertEquals("127.0.0.1", host)
            assertEquals(80, port)
        } finally {
            restore(originalHost, originalPort)
        }
    }

    private fun restore(host: String?, port: Int) {
        val prefs = node()
        if (host != null) prefs.put("host", host) else prefs.remove("host")
        if (port != ABSENT) prefs.putInt("port", port) else prefs.remove("port")
        prefs.flush()
    }

    private companion object {
        // Port values are 1-65535, so -1 unambiguously means "absent".
        const val ABSENT = -1
    }
}