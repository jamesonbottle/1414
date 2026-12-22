package io.github.jamesonbottle.screenshare.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameMappingTest {
    @Test
    fun sameShapeChangesNothing() {
        val mapping = FrameMapping(540, 1200, 1080, 2400)
        for (spot in listOf(Spot(0, 0), Spot(12345, 54321), Spot(65535, 65535))) {
            assertTrue(mapping.onScreen(spot))
            assertEquals(spot, mapping.toScreen(spot))
        }
        assertEquals(1000, mapping.dy(1000))
    }

    @Test
    fun barsAtTheSidesAreRemoved() {
        // A square screen in a 2:1 frame covers the middle half of the width.
        val mapping = FrameMapping(200, 100, 100, 100)
        assertFalse(mapping.onScreen(Spot(0, 100)))
        assertFalse(mapping.onScreen(Spot(65535, 100)))
        assertTrue(mapping.onScreen(Spot(32768, 100)))
        assertEquals(0, mapping.toScreen(Spot(0, 0)).x)
        assertEquals(65535, mapping.toScreen(Spot(65535, 0)).x)
        assertEquals(32768.0, mapping.toScreen(Spot(32768, 0)).x.toDouble(), 2.0)
        assertEquals(16384.0, mapping.toScreen(Spot(24576, 0)).x.toDouble(), 2.0)
    }

    @Test
    fun barsAboveAndBelowAreRemoved() {
        val mapping = FrameMapping(100, 200, 100, 100)
        assertFalse(mapping.onScreen(Spot(100, 0)))
        assertEquals(16384.0, mapping.toScreen(Spot(0, 24576)).y.toDouble(), 2.0)
        assertEquals(500, mapping.dy(1000))
    }
}
