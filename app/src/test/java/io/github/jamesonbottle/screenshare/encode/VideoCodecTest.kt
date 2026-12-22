package io.github.jamesonbottle.screenshare.encode

import io.github.jamesonbottle.screenshare.net.VideoOffer
import io.github.jamesonbottle.screenshare.net.VideoQueue
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoCodecTest {
    private fun unit(header: Int) = byteArrayOf(0, 0, 0, 1, header.toByte(), 1, 2)

    // H.265 headers are type shl 1.
    private val vps = unit(32 shl 1)
    private val sps = unit(33 shl 1)
    private val pps = unit(34 shl 1)
    private val idr = unit(19 shl 1)
    private val delta = unit(1 shl 1)

    @Test
    fun hevcKeyframesAreTheIrapTypes() {
        for (type in 0..40) {
            assertEquals("type $type", type in 16..21, VideoCodec.H265.isKeyframe(unit(type shl 1)))
        }
    }

    @Test
    fun hevcParameterSetsArePrependedOnce() {
        val sent = mutableListOf<ByteArray>()
        val units = AccessUnits(0, VideoCodec.H265) { _, data -> sent += data }
        val config = vps + sps + pps

        units.add(config, 0, codecConfig = true, keyframe = false)
        units.add(idr, 1, codecConfig = false, keyframe = true)
        units.flush()
        units.add(config + idr, 2, codecConfig = false, keyframe = true)
        units.flush()

        assertArrayEquals(config + idr, sent[0])
        assertArrayEquals(config + idr, sent[1])
    }

    @Test
    fun partsOfOnePictureAreSentTogether() {
        val sent = mutableListOf<Pair<Long, ByteArray>>()
        val units = AccessUnits(0, VideoCodec.H265) { pts, data -> sent += pts to data }
        val config = vps + sps + pps

        units.add(config, 0, codecConfig = true, keyframe = false)
        units.add(idr, 10, codecConfig = false, keyframe = true)
        units.add(idr, 10, codecConfig = false, keyframe = true)
        assertTrue(units.pending)
        assertTrue(sent.isEmpty())
        // The next picture's first part ends the one before.
        units.add(delta, 20, codecConfig = false, keyframe = false)
        units.flush()

        assertEquals(listOf(10L, 20L), sent.map { it.first })
        assertArrayEquals(config + idr + idr, sent[0].second)
        assertArrayEquals(delta, sent[1].second)
        assertFalse(units.pending)
    }

    @Test
    fun flaggedPartsAreSentAtTheLastOne() {
        val sent = mutableListOf<ByteArray>()
        val units = AccessUnits(0, VideoCodec.H265) { _, data -> sent += data }

        units.add(delta, 10, codecConfig = false, keyframe = false, partial = true)
        // The encoder said more follows, so time alone must not end the picture.
        assertFalse(units.pending)
        units.add(delta, 10, codecConfig = false, keyframe = false)

        assertEquals(1, sent.size)
        assertArrayEquals(delta + delta, sent[0])
    }

    @Test
    fun hevcQueueStartsAtAKeyframe() {
        val queue = VideoQueue(4).apply { codec = VideoCodec.H265 }

        assertEquals(VideoOffer.BROKE_CHAIN, queue.offer(0, delta))
        assertEquals(VideoOffer.QUEUED, queue.offer(1, vps + sps + pps + idr))
        assertEquals(VideoOffer.QUEUED, queue.offer(2, delta))
    }

    @Test
    fun helloNamesTheCodecOnlyForHevc() {
        fun hello(codec: VideoCodec) = HelloMessage.create("P", 288, 640, 30, false, videoCodec = codec)

        assertFalse(String(hello(VideoCodec.H264).toJson()).contains("videoCodec"))
        val hevc = hello(VideoCodec.H265).toJson()
        assertTrue(String(hevc).contains("\"videoCodec\":\"h265\""))
        assertEquals(VideoCodec.H265, HelloMessage.parse(hevc).videoCodec)
    }
}
