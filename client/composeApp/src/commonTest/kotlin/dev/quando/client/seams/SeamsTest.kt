package dev.quando.client.seams

import kotlin.test.Test
import kotlin.test.assertEquals

class SeamsTest {
    @Test
    fun testAddressPersistenceRoundTrip() {
        val persistence = AddressPersistence()
        persistence.saveAddress("192.168.1.50", 8080)
        val (host, port) = persistence.getSavedAddress("127.0.0.1", 80)
        assertEquals("192.168.1.50", host)
        assertEquals(8080, port)
    }

    @Test
    fun testOrientationSource() {
        val source = OrientationSource()
        assertEquals("landscape", source.getCurrentOrientation())
    }
}
