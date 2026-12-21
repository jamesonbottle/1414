package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class EncoderConfigTest {
    private fun size(width: Int, height: Int) = EncoderConfig.forDisplay(width, height).let { it.width to it.height }

    @Test
    fun scalesTheLongSideTo1920AndAlignsTo16() {
        assertEquals(864 to 1920, size(1080, 2400))
        assertEquals(1920 to 864, size(2400, 1080))
        assertEquals(720 to 1280, size(720, 1280))
        assertEquals(16 to 1920, size(1, 4000))
    }

    @Test
    fun bitrateStaysInRange() {
        assertEquals(2_000_000, EncoderConfig.forDisplay(320, 480).bitrate)
        assertEquals(7_464_960, EncoderConfig.forDisplay(1080, 2400).bitrate)
        assertEquals(12_000_000, EncoderConfig.forDisplay(1920, 1920).bitrate)
    }
}
