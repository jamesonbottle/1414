package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo.CodecProfileLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class HevcLevelTest {
    @Test
    fun takesTheLowestLevelThatHoldsSizeRateAndBitrate() {
        assertEquals(CodecProfileLevel.HEVCMainTierLevel4, HevcLevel.of(864, 1920, 30, 7_000_000))
        assertEquals(CodecProfileLevel.HEVCMainTierLevel41, HevcLevel.of(864, 1920, 60, 12_000_000))
        assertEquals(CodecProfileLevel.HEVCMainTierLevel51, HevcLevel.of(864, 1920, 30, 40_000_000))
        assertEquals(CodecProfileLevel.HEVCMainTierLevel52, HevcLevel.of(4096, 4096, 60, 50_000_000))
    }
}
