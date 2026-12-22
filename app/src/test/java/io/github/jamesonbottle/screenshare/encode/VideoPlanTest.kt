package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPlanTest {
    private val even = SizeStep(2, 2)

    private fun size(width: Int, height: Int, choice: SizeChoice, step: SizeStep = even) =
        planVideo(width, height, VideoChoice(size = choice), step).let { it.width to it.height }

    @Test
    fun longSideKeepsTheShapeAndNeverScalesUp() {
        assertEquals(864 to 1920, size(1080, 2400, SizeChoice.LongSide(1920)))
        assertEquals(1920 to 864, size(2400, 1080, SizeChoice.LongSide(1920)))
        assertEquals(720 to 1280, size(720, 1280, SizeChoice.LongSide(1920)))
        assertEquals(442 to 960, size(1080, 2340, SizeChoice.LongSide(960)))
    }

    @Test
    fun nativeAndExactSizesFollowTheEncoderStep() {
        assertEquals(1080 to 2340, size(1080, 2340, SizeChoice.Native))
        assertEquals(1072 to 2336, size(1080, 2340, SizeChoice.Native, SizeStep(16, 16)))
        assertEquals(1920 to 1080, size(1080, 2400, SizeChoice.Exact(1921, 1080)))
        assertEquals(16 to 1920, size(1, 4000, SizeChoice.LongSide(1920), SizeStep(16, 16)))
    }

    @Test
    fun automaticBitrateStaysInRangeAndAChosenOneWins() {
        fun bitrate(width: Int, height: Int, choice: VideoChoice = VideoChoice()) =
            planVideo(width, height, choice, even).bitrate

        assertEquals(2_000_000, bitrate(320, 480))
        assertEquals(7_464_960, bitrate(1080, 2400))
        assertEquals(12_000_000, bitrate(1920, 1920))
        assertEquals(20_000_000, bitrate(1440, 3120, VideoChoice(fps = 60, size = SizeChoice.Native)))
        assertEquals(30_000_000, bitrate(1080, 2400, VideoChoice(bitrate = 30_000_000)))
    }
}
