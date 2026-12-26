package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AccessUnitsTest {
    private val sent = mutableListOf<Pair<Long, ByteArray>>()
    private val units = AccessUnits(originUs = 1_000) { pts, data -> sent += pts to data }

    private val sps = byteArrayOf(0, 0, 0, 1, 0x67, 1)
    private val idr = byteArrayOf(0, 0, 0, 1, 0x65, 2)
    private val delta = byteArrayOf(0, 0, 0, 1, 0x41, 3)

    @Test
    fun parameterSetsArePrependedToABareKeyframe() {
        units.add(sps, 0, codecConfig = true, keyframe = false)
        units.add(idr, 500, codecConfig = false, keyframe = true)

        assertEquals(1, sent.size)
        assertArrayEquals(sps + idr, sent[0].second)
    }

    @Test
    fun keyframeThatHasParameterSetsIsLeftAlone() {
        units.add(sps, 0, codecConfig = true, keyframe = false)
        units.add(sps + idr, 500, codecConfig = false, keyframe = true)

        assertArrayEquals(sps + idr, sent[0].second)
    }

    @Test
    fun timestampsCountFromTheOriginAndNeverGoNegative() {
        units.add(delta, 1_000, codecConfig = false, keyframe = false)
        units.add(delta, 34_000, codecConfig = false, keyframe = false)
        units.add(delta, 500, codecConfig = false, keyframe = false)

        assertEquals(listOf(0L, 33_000L, 0L), sent.map { it.first })
    }

    @Test
    fun emptyOutputIsIgnored() {
        units.add(ByteArray(0), 10, codecConfig = false, keyframe = false)

        assertEquals(0, sent.size)
    }

    @Test
    fun hevcParameterSetsGoBehindTheDelimiter() {
        val units = AccessUnits(0, VideoCodec.HEVC) { pts, data -> sent += pts to data }
        val config = byteArrayOf(0, 0, 0, 1, 0x40, 1, 0, 0, 0, 1, 0x42, 1, 0, 0, 0, 1, 0x44, 1)
        val delimiter = byteArrayOf(0, 0, 0, 1, 0x46, 1)
        val keyframe = byteArrayOf(0, 0, 0, 1, 0x26, 1)
        units.add(config, 0, codecConfig = true, keyframe = false)
        units.add(delimiter + keyframe, 1, codecConfig = false, keyframe = true)
        units.add(keyframe, 2, codecConfig = false, keyframe = true)
        units.add(config + keyframe, 3, codecConfig = false, keyframe = true)

        assertArrayEquals(delimiter + config + keyframe, sent[0].second)
        assertArrayEquals(config + keyframe, sent[1].second)
        assertArrayEquals(config + keyframe, sent[2].second)
    }
}
