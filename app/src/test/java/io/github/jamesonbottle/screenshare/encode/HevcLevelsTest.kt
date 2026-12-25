package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo.CodecProfileLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HevcLevelsTest {
    private fun main(level: Int) = listOf(ProfileLevel(CodecProfileLevel.HEVCProfileMain, level))

    // An encoder that offers everything.
    private val all = main(CodecProfileLevel.HEVCHighTierLevel62)

    private fun choose(width: Int, height: Int, fps: Int, bitrate: Int, advertised: List<ProfileLevel> = all) =
        HevcLevels.choose(width, height, fps, bitrate, advertised)

    private fun refusal(
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Int,
        advertised: List<ProfileLevel> = all,
    ): String = assertThrows(IllegalStateException::class.java) {
        choose(width, height, fps, bitrate, advertised)
    }.message.orEmpty()

    @Test
    fun theLowestMainTierLevelThatHoldsTheStream() {
        assertEquals("Main 4", choose(864, 1920, 30, 7_464_960).name)
        assertEquals("Main 4.1", choose(864, 1920, 60, 12_000_000).name)
        assertEquals("Main 5", choose(1080, 2400, 30, 12_000_000).name)
        assertEquals("Main 5.1", choose(1440, 3200, 60, 12_000_000).name)
        assertEquals("Main 5.2", choose(864, 1920, 30, 50_000_000).name)
        assertEquals("Main 2.1", choose(144, 320, 30, 2_000_000).name)
    }

    @Test
    fun theChoiceCarriesTheAndroidConstant() {
        assertEquals(CodecProfileLevel.HEVCMainTierLevel41, choose(864, 1920, 60, 12_000_000).constant)
    }

    @Test
    fun highTierIsUsedWhenNoOfferedMainTierLevelHoldsTheBitrate() {
        val chosen = choose(864, 1920, 30, 50_000_000, main(CodecProfileLevel.HEVCHighTierLevel41))

        assertEquals("High 4.1", chosen.name)
        assertEquals(CodecProfileLevel.HEVCHighTierLevel41, chosen.constant)
    }

    @Test
    fun aMainTierEntryDoesNotOfferHighTier() {
        assertTrue(refusal(864, 1920, 30, 50_000_000, main(CodecProfileLevel.HEVCMainTierLevel51)).contains("Main 5.2"))
    }

    @Test
    fun aLevelTheEncoderDoesNotOfferIsNamed() {
        val message = refusal(864, 1920, 60, 12_000_000, main(CodecProfileLevel.HEVCMainTierLevel4))

        assertTrue(message, message.contains("Main 4.1"))
    }

    @Test
    fun anotherProfileOffersNothing() {
        val main10 = listOf(ProfileLevel(CodecProfileLevel.HEVCProfileMain10, CodecProfileLevel.HEVCHighTierLevel62))

        assertTrue(refusal(864, 1920, 30, 8_000_000, main10).contains("does not offer"))
    }

    @Test
    fun aStreamBeyondEveryLevelSaysSo() {
        assertTrue(refusal(864, 1920, 30, 900_000_000).contains("has no level"))
    }
}
