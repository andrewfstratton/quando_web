package dev.quando.client.seams

import kotlin.test.Test
import kotlin.test.assertEquals

class SeamsTest {
    @Test
    fun testOrientationSource() {
        val source = OrientationSource()
        assertEquals("landscape", source.getCurrentOrientation())
    }
}
