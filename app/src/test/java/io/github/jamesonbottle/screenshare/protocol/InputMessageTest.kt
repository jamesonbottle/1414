package io.github.jamesonbottle.screenshare.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.ProtocolException

class InputMessageTest {
    @Test
    fun decodesPointer() {
        assertEquals(
            InputMessage.Pointer(InputMessage.POINTER_MOVE, 0x1234, 0xABCD),
            InputMessage.decode(FrameType.POINTER, byteArrayOf(1, 0x12, 0x34, 0xAB.toByte(), 0xCD.toByte())),
        )
        assertEquals(InputMessage.POINTER_DOWN, (InputMessage.decode(FrameType.POINTER, byteArrayOf(0, 0, 0, 0, 0)) as InputMessage.Pointer).action)
        assertEquals(InputMessage.POINTER_UP, (InputMessage.decode(FrameType.POINTER, byteArrayOf(2, 0, 0, 0, 0)) as InputMessage.Pointer).action)
    }

    @Test
    fun coordinatesAreUnsigned() {
        val max = byteArrayOf(2, -1, -1, -1, -1)
        assertEquals(InputMessage.Pointer(InputMessage.POINTER_UP, 65535, 65535), InputMessage.decode(FrameType.POINTER, max))
    }

    @Test
    fun decodesScrollWithSignedDy() {
        assertEquals(
            InputMessage.Scroll(0x0102, 0x0304, 0x0506),
            InputMessage.decode(FrameType.SCROLL, byteArrayOf(1, 2, 3, 4, 5, 6)),
        )
        assertEquals(
            InputMessage.Scroll(0, 0, -2),
            InputMessage.decode(FrameType.SCROLL, byteArrayOf(0, 0, 0, 0, -1, -2)),
        )
        assertEquals(
            InputMessage.Scroll(0, 0, -32768),
            InputMessage.decode(FrameType.SCROLL, byteArrayOf(0, 0, 0, 0, 0x80.toByte(), 0)),
        )
    }

    @Test
    fun decodesNav() {
        assertEquals(InputMessage.Nav(InputMessage.NAV_BACK), InputMessage.decode(FrameType.NAV, byteArrayOf(0)))
        assertEquals(InputMessage.Nav(InputMessage.NAV_HOME), InputMessage.decode(FrameType.NAV, byteArrayOf(1)))
        assertEquals(InputMessage.Nav(InputMessage.NAV_RECENTS), InputMessage.decode(FrameType.NAV, byteArrayOf(2)))
    }

    @Test
    fun wrongLengthIsAProtocolError() {
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.POINTER, ByteArray(4)) }
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.POINTER, ByteArray(6)) }
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.SCROLL, ByteArray(5)) }
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.NAV, ByteArray(0)) }
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.NAV, ByteArray(2)) }
    }

    @Test
    fun unknownActionIsAProtocolError() {
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.POINTER, byteArrayOf(3, 0, 0, 0, 0)) }
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.NAV, byteArrayOf(3)) }
    }

    @Test
    fun otherFrameTypesAreNotControlFrames() {
        assertThrows(ProtocolException::class.java) { InputMessage.decode(FrameType.VIDEO, ByteArray(5)) }
    }
}
