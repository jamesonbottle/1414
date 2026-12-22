package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class AdtsTest {
    @Test
    fun headerDescribes48kStereoLcAndTheFrameLength() {
        val framed = Adts.wrap(byteArrayOf(1, 2, 3))

        // length 10 = 7 + 3
        val header = intArrayOf(0xFF, 0xF1, 0x4C, 0x80, 0x01, 0x5F, 0xFC)
        assertArrayEquals(ByteArray(7) { header[it].toByte() } + byteArrayOf(1, 2, 3), framed)
    }
}
