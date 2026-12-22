package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AccessUnitsTest {
    private val sent = mutableListOf<Pair<Long, ByteArray>>()
    private val keyframes = mutableListOf<Boolean>()
    private val units = AccessUnits(originUs = 1_000) { pts, data, keyframe ->
        sent += pts to data
        keyframes += keyframe
    }

    private val sps = byteArrayOf(0, 0, 0, 1, 0x67, 1)
    private val idr = byteArrayOf(0, 0, 0, 1, 0x65, 2)
    private val delta = byteArrayOf(0, 0, 0, 1, 0x41, 3)

    @Test
    fun parameterSetsArePrependedToEveryKeyframe() {
        units.add(sps, 0, codecConfig = true, keyframe = false)
        units.add(idr, 500, codecConfig = false, keyframe = true)

        assertEquals(1, sent.size)
        assertArrayEquals(sps + idr, sent[0].second)
    }

    @Test
    fun deltaFramesPassUntouchedAndAreNotKeyframes() {
        units.add(sps, 0, codecConfig = true, keyframe = false)
        units.add(idr, 500, codecConfig = false, keyframe = true)
        units.add(delta, 600, codecConfig = false, keyframe = false)
        units.add(idr, 700, codecConfig = false, keyframe = true)

        assertArrayEquals(delta, sent[1].second)
        assertArrayEquals(sps + idr, sent[2].second)
        assertEquals(listOf(true, false, true), keyframes)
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
}
