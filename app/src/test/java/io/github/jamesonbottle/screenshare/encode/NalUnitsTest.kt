package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NalUnitsTest {
    private fun h265(type: Int) = byteArrayOf(0, 0, 0, 1, (type shl 1).toByte(), 1, 9)

    @Test
    fun h265KeyframesAreTheIrapPictures() {
        for (type in 16..21) assertTrue(NalUnits.hasKeyframe(h265(type), VideoCodec.H265))
        for (type in listOf(1, 15, 22, 32)) assertFalse(NalUnits.hasKeyframe(h265(type), VideoCodec.H265))
    }

    @Test
    fun h265ParameterSetsStartWithTheVps() {
        assertTrue(NalUnits.hasParameterSets(h265(32) + h265(19), VideoCodec.H265))
        assertFalse(NalUnits.hasParameterSets(h265(19), VideoCodec.H265))
    }
}
