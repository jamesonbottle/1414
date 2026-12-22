package io.github.jamesonbottle.screenshare.protocol

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.ProtocolException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FrameCodecTest {
    private val allTypes = intArrayOf(
        FrameType.HELLO,
        FrameType.ACCEPT,
        FrameType.REJECT,
        FrameType.VIDEO,
        FrameType.REQUEST_KEYFRAME,
        FrameType.BYE,
        FrameType.POINTER,
        FrameType.SCROLL,
        FrameType.NAV,
        FrameType.AUDIO,
    )

    private fun encode(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val bytes = ByteArrayOutputStream()
        FrameCodec.write(DataOutputStream(bytes), type, payload)
        return bytes.toByteArray()
    }

    private fun reader(vararg bytes: Int) =
        DataInputStream(ByteArrayInputStream(ByteArray(bytes.size) { bytes[it].toByte() }))

    @Test
    fun roundTripKeepsTypeAndPayload() {
        val payload = byteArrayOf(1, 2, 3, -6)
        for (type in allTypes) {
            val frame = FrameCodec.read(DataInputStream(ByteArrayInputStream(encode(type, payload))))

            assertNotNull(frame)
            assertEquals(type, frame!!.type)
            assertArrayEquals(payload, frame.payload)
        }
    }

    @Test
    fun writeEmitsTypeThenBigEndianLengthThenPayload() {
        val bytes = encode(FrameType.VIDEO, ByteArray(258))

        assertEquals(5 + 258, bytes.size)
        assertArrayEquals(byteArrayOf(0x04, 0x00, 0x00, 0x01, 0x02), bytes.copyOfRange(0, 5))
    }

    @Test
    fun emptyPayloadRoundTrip() {
        val bytes = encode(FrameType.ACCEPT)

        assertArrayEquals(byteArrayOf(0x02, 0, 0, 0, 0), bytes)
        val frame = FrameCodec.read(DataInputStream(ByteArrayInputStream(bytes)))
        assertEquals(FrameType.ACCEPT, frame!!.type)
        assertEquals(0, frame.payload.size)
    }

    @Test
    fun payloadAtLimitRoundTrip() {
        val payload = ByteArray(FrameCodec.MAX_PAYLOAD)
        payload[payload.size - 1] = 7

        val frame = FrameCodec.read(DataInputStream(ByteArrayInputStream(encode(FrameType.VIDEO, payload))))

        assertEquals(FrameCodec.MAX_PAYLOAD, frame!!.payload.size)
        assertEquals(7.toByte(), frame.payload.last())
    }

    @Test
    fun severalFramesThenNullAtCleanEnd() {
        val bytes = encode(FrameType.HELLO, byteArrayOf(1)) + encode(FrameType.BYE)
        val input = DataInputStream(ByteArrayInputStream(bytes))

        assertEquals(FrameType.HELLO, FrameCodec.read(input)!!.type)
        assertEquals(FrameType.BYE, FrameCodec.read(input)!!.type)
        assertNull(FrameCodec.read(input))
    }

    @Test
    fun emptyStreamReturnsNull() {
        assertNull(FrameCodec.read(reader()))
    }

    @Test
    fun oversizeLengthThrowsBeforeReadingPayload() {
        // 8 MiB + 1 in the header, no payload bytes behind it: the cap must be checked first.
        assertThrows(ProtocolException::class.java) {
            FrameCodec.read(reader(0x04, 0x00, 0x80, 0x00, 0x01))
        }
    }

    @Test
    fun lengthWithHighBitSetIsOversize() {
        assertThrows(ProtocolException::class.java) {
            FrameCodec.read(reader(0x04, 0xFF, 0xFF, 0xFF, 0xFF))
        }
    }

    @Test
    fun writeOversizePayloadThrows() {
        val bytes = ByteArrayOutputStream()

        assertThrows(IllegalArgumentException::class.java) {
            FrameCodec.write(DataOutputStream(bytes), FrameType.VIDEO, ByteArray(FrameCodec.MAX_PAYLOAD + 1))
        }
        assertEquals(0, bytes.size())
    }

    @Test
    fun truncatedHeaderThrows() {
        for (header in listOf(intArrayOf(0x04), intArrayOf(0x04, 0, 0), intArrayOf(0x04, 0, 0, 0))) {
            assertThrows(EOFException::class.java) { FrameCodec.read(reader(*header)) }
        }
    }

    @Test
    fun truncatedPayloadThrows() {
        assertThrows(EOFException::class.java) {
            FrameCodec.read(reader(0x04, 0x00, 0x00, 0x00, 0x05, 1, 2))
        }
    }

    @Test
    fun unknownOrReservedTypeThrows() {
        for (type in intArrayOf(0x00, 0x0A, 0x11, 0xFF)) {
            assertThrows(ProtocolException::class.java) { FrameCodec.read(reader(type, 0, 0, 0, 0)) }
        }
    }

    @Test
    fun writeUnknownTypeThrows() {
        assertThrows(IllegalArgumentException::class.java) { encode(0x11) }
    }
}
