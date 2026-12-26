package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NalUnitsTest {
    private fun unit(header: Int) = byteArrayOf(0, 0, 0, 1, header.toByte(), 1)

    @Test
    fun hevcKeyframesAreIdrAndCra() {
        for (header in listOf(0x26, 0x28, 0x2A)) assertTrue(NalUnits.hasKeyframe(unit(header), VideoCodec.HEVC))
        for (header in listOf(0x02, 0x40, 0x42, 0x44, 0x46)) {
            assertFalse(NalUnits.hasKeyframe(unit(header), VideoCodec.HEVC))
        }
    }

    @Test
    fun theCodecDecidesHowAHeaderIsRead() {
        // An H.264 slice reads as an HEVC parameter set, and one of type 1 as an HEVC keyframe.
        assertTrue(NalUnits.hasParameterSets(unit(0x41), VideoCodec.HEVC))
        assertTrue(NalUnits.hasKeyframe(unit(0x21), VideoCodec.HEVC))
        assertFalse(NalUnits.hasKeyframe(unit(0x21), VideoCodec.H264))
        assertFalse(NalUnits.hasKeyframe(unit(0x26), VideoCodec.H264))
    }

    @Test
    fun delimiterLengthCoversOnlyALeadingHevcDelimiter() {
        assertEquals(6, NalUnits.delimiterLength(unit(0x46) + unit(0x26), VideoCodec.HEVC))
        assertEquals(6, NalUnits.delimiterLength(unit(0x46), VideoCodec.HEVC))
        assertEquals(0, NalUnits.delimiterLength(unit(0x26), VideoCodec.HEVC))
        assertEquals(0, NalUnits.delimiterLength(unit(0x46), VideoCodec.H264))
    }
}
