package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class EncoderConfigTest {
    private fun size(width: Int, height: Int, w: String = "", h: String = "") =
        EncoderConfig.forDisplay(width, height, StreamSettings.INITIAL.copy(width = w, height = h)).let { it.width to it.height }

    private fun bitrate(mbps: String, fps: Int = 30) =
        EncoderConfig.forDisplay(1080, 2400, StreamSettings.INITIAL.copy(bitrateMbps = mbps, fps = fps)).bitrate

    @Test
    fun automaticSizeScalesTheLongSideTo1920AndAlignsTo16() {
        assertEquals(864 to 1920, size(1080, 2400))
        assertEquals(1920 to 864, size(2400, 1080))
        assertEquals(720 to 1280, size(720, 1280))
        assertEquals(16 to 1920, size(1, 4000))
    }

    @Test
    fun widthAndHeightAreLimitsAndTheScreenShapeIsKept() {
        assertEquals(486 to 1080, size(1080, 2400, "1920", "1080"))
        assertEquals(324 to 720, size(1080, 2400, "1280", "720"))
        assertEquals(1280 to 576, size(2400, 1080, "1280", "720"))
    }

    @Test
    fun oneChosenSideTakesTheOtherFromTheScreen() {
        assertEquals(720 to 1600, size(1080, 2400, w = "720"))
        assertEquals(720 to 1600, size(1080, 2400, h = "1600"))
    }

    @Test
    fun chosenSidesAreEvenAndInRange() {
        assertEquals(324 to 720, size(1080, 2400, "1081", "721"))
        assertEquals(1842 to 4096, size(1080, 2400, "9999"))
        assertEquals(144 to 320, size(1080, 2400, h = "10"))
    }

    @Test
    fun automaticBitrateStaysInRange() {
        assertEquals(2_000_000, EncoderConfig.forDisplay(320, 480, StreamSettings.INITIAL).bitrate)
        assertEquals(7_464_960, bitrate(""))
        assertEquals(12_000_000, bitrate("", fps = 60))
    }

    @Test
    fun chosenBitrateAcceptsACommaAndStaysInRange() {
        assertEquals(8_000_000, bitrate("8"))
        assertEquals(2_500_000, bitrate("2,5"))
        assertEquals(1_000_000, bitrate("0.1"))
        assertEquals(50_000_000, bitrate("999"))
        assertEquals(7_464_960, bitrate("."))
    }

    @Test
    fun codecComesFromTheSettingsAndDoesNotChangeSizeOrBitrate() {
        val h264 = EncoderConfig.forDisplay(1080, 2400, StreamSettings.INITIAL)
        val h265 = EncoderConfig.forDisplay(1080, 2400, StreamSettings.INITIAL.copy(videoCodec = H265Codec))

        assertEquals(H264Codec, h264.codec)
        assertEquals(h264.copy(codec = H265Codec), h265)
    }

    @Test
    fun fpsComesFromTheSettings() {
        assertEquals(30, EncoderConfig.forDisplay(1080, 2400, StreamSettings.INITIAL).fps)
        assertEquals(60, EncoderConfig.forDisplay(1080, 2400, StreamSettings.INITIAL.copy(fps = 60)).fps)
    }
}
