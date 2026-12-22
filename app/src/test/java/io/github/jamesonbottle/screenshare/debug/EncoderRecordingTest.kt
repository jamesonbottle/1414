package io.github.jamesonbottle.screenshare.debug

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.DataInputStream

class EncoderRecordingTest {
    @Test
    fun recordsKeepTimeFlagsAndBytes() {
        val recording = EncoderRecording()
        recording.text("phone")
        recording.buffer(byteArrayOf(0, 0, 1, 0x26), 42, 9)

        val input = DataInputStream(recording.toByteArray().inputStream())
        assertEquals(EncoderRecording.MAGIC, String(ByteArray(8).also(input::readFully)))
        assertEquals(EncoderRecording.TEXT, input.readByte().toInt())
        input.readLong()
        input.readInt()
        assertEquals("phone", String(ByteArray(input.readInt()).also(input::readFully)))
        assertEquals(EncoderRecording.BUFFER, input.readByte().toInt())
        assertEquals(42L, input.readLong())
        assertEquals(9, input.readInt())
        assertArrayEquals(byteArrayOf(0, 0, 1, 0x26), ByteArray(input.readInt()).also(input::readFully))
        assertEquals(0, input.available())
    }
}
