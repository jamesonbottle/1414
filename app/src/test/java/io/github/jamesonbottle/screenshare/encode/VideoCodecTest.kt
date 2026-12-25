package io.github.jamesonbottle.screenshare.encode

import io.github.jamesonbottle.screenshare.encode.Samples.bytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoCodecTest {
    @Test
    fun codecsAreFoundByTheirWireNames() {
        assertEquals(listOf(H264Codec, H265Codec), VideoCodec.entries)
        assertEquals(H264Codec, VideoCodec.fromWireName("h264"))
        assertEquals(H265Codec, VideoCodec.fromWireName("h265"))
        assertNull(VideoCodec.fromWireName("hevc"))
        assertNull(VideoCodec.fromWireName(null))
    }

    @Test
    fun h264StartsAtAnIdrOnly() {
        for (type in 1..23) {
            val unit = byteArrayOf(0, 0, 1, type.toByte(), 9)
            assertEquals("type $type", type == 5, H264Codec.isRandomAccessUnit(unit))
        }
    }

    @Test
    fun h265StartsAtAnyRandomAccessPicture() {
        for (type in 0..63) {
            val unit = byteArrayOf(0, 0, 1, (type shl 1).toByte(), 1, 9)
            assertEquals("type $type", type in 16..21, H265Codec.isRandomAccessUnit(unit))
        }
    }

    @Test
    fun aRandomAccessSliceBehindParameterSetsIsFound() {
        for ((codec, stream) in Samples.all) {
            assertTrue(codec.label, codec.isRandomAccessUnit(stream.parameterSets + stream.randomSlice))
            assertFalse(codec.label, codec.isRandomAccessUnit(stream.parameterSets))
            assertFalse(codec.label, codec.isRandomAccessUnit(stream.delta))
        }
    }

    @Test
    fun parameterSetsMustAllBeThere() {
        for ((codec, stream) in Samples.all) {
            assertTrue(codec.label, codec.hasParameterSets(stream.parameterSets + stream.randomSlice))
            assertFalse(codec.label, codec.hasParameterSets(stream.randomSlice))
        }
        // An SPS without the rest is not enough.
        assertFalse(H265Codec.hasParameterSets(bytes("00000001") + Samples.h265.sps))
    }

    @Test
    fun theSpsIsCutOutOfTheBuffer() {
        for ((codec, stream) in Samples.all) {
            assertArrayEquals(codec.label, stream.sps, codec.sps(stream.parameterSets + stream.randomSlice))
            assertNull(codec.label, codec.sps(stream.delta))
        }
    }

    @Test
    fun h265SpsIsDescribedThroughItsEscapes() {
        assertEquals("Main · Main tier · level 4.1", H265Codec.describeSps(Samples.h265.sps))
        assertEquals(
            "Main · High tier · level 5.1",
            H265Codec.describeSps(bytes("420101216000000300900000030000030099")),
        )
    }

    @Test
    fun h264SpsIsDescribed() {
        assertEquals("Constrained Baseline · level 4", H264Codec.describeSps(Samples.h264.sps))
        assertEquals("High · level 4.2", H264Codec.describeSps(bytes("6764002aac")))
    }
}
