package io.github.jamesonbottle.screenshare.input

import io.github.jamesonbottle.screenshare.protocol.InputMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PictureMappingTest {
    // A 1000x2000 screen in a 2000x2000 frame covers the middle half of its width.
    private val mapping = PictureMapping(2000, 2000, 1000, 2000)

    @Test
    fun sameShapeChangesNothing() {
        val same = PictureMapping(540, 1200, 1080, 2400)
        val pointer = InputMessage.Pointer(0, 0, 65535)

        assertEquals(pointer, same.toScreen(pointer))
    }

    @Test
    fun coordinatesAreTakenFromThePartTheScreenCovers() {
        assertEquals(InputMessage.Pointer(0, 0, 100), mapping.toScreen(InputMessage.Pointer(0, 16384, 100)))
        assertEquals(InputMessage.Pointer(0, 65535, 100), mapping.toScreen(InputMessage.Pointer(0, 49151, 100)))
    }

    @Test
    fun startingOnABarIsIgnoredAndMovingOntoOneIsClamped() {
        assertNull(mapping.toScreen(InputMessage.Pointer(0, 100, 100)))
        assertNull(mapping.toScreen(InputMessage.Scroll(65000, 100, 50)))
        assertEquals(InputMessage.Pointer(1, 0, 100), mapping.toScreen(InputMessage.Pointer(1, 100, 100)))
        assertEquals(InputMessage.Pointer(2, 65535, 100), mapping.toScreen(InputMessage.Pointer(2, 65000, 100)))
    }

    @Test
    fun scrollDistanceGrowsWhenTheScreenIsShorterThanTheFrame() {
        val wide = PictureMapping(2000, 2000, 2000, 800) // covers 40% of the height

        assertEquals(InputMessage.Scroll(100, 32769, -250), wide.toScreen(InputMessage.Scroll(100, 32768, -100)))
    }

    @Test
    fun navigationPassesThrough() {
        assertEquals(InputMessage.Nav(1), mapping.toScreen(InputMessage.Nav(1)))
    }
}
