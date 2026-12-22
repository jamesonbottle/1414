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
    fun followsTheChosenResolutionFpsAndBitrate() {
        fun config(settings: CaptureSettings) = EncoderConfig.forDisplay(1440, 3120, settings)

        val native = config(CaptureSettings(fps = 60, resolution = Resolution.NATIVE))
        assertEquals(EncoderConfig(1440, 3120, 60, 20_000_000), native)
        val small = config(CaptureSettings(resolution = Resolution.P960, bitrateText = "7,5"))
        assertEquals(EncoderConfig(432, 960, 30, 7_500_000), small)
        // Never scaled up.
        assertEquals(720, EncoderConfig.forDisplay(720, 1280, CaptureSettings(resolution = Resolution.P1920)).width)
    }

    @Test
    fun customWidthAndHeightAreTakenAsTyped() {
        fun config(width: String, height: String) = EncoderConfig.forDisplay(
            1080, 2400, CaptureSettings(resolution = Resolution.CUSTOM, widthText = width, heightText = height),
        ).let { it.width to it.height }

        assertEquals(1920 to 1080, config("1920", "1080"))
        assertEquals(1080 to 1920, config(" 1081", "1920"))
        assertEquals(864 to 1920, config("", "1080"))
        assertEquals(864 to 1920, config("1920", "9000"))
    }

    @Test
    fun bitrateStaysInRange() {
        assertEquals(2_000_000, EncoderConfig.forDisplay(320, 480).bitrate)
        assertEquals(7_464_960, EncoderConfig.forDisplay(1080, 2400).bitrate)
        assertEquals(12_000_000, EncoderConfig.forDisplay(1920, 1920).bitrate)
    }
}
