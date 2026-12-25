package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.AccessUnit
import io.github.jamesonbottle.screenshare.encode.Samples
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoQueueTest {
    @Test
    fun startsAndRecoversAtARandomAccessUnitOfEitherCodec() {
        for ((codec, stream) in Samples.all) {
            fun unit(pts: Long, data: ByteArray) = AccessUnit(pts, data, codec.isRandomAccessUnit(data))
            val key = stream.parameterSets + stream.randomSlice
            val queue = VideoQueue(capacity = 1)

            assertEquals(codec.label, VideoOffer.BROKE_CHAIN, queue.offer(unit(0, stream.delta)))
            assertEquals(codec.label, VideoOffer.DROPPED, queue.offer(unit(1, stream.delta)))
            assertEquals(codec.label, VideoOffer.QUEUED, queue.offer(unit(7, key)))
            assertEquals(codec.label, VideoOffer.BROKE_CHAIN, queue.offer(unit(8, stream.delta))) // full

            val payload = queue.payloads.tryReceive().getOrThrow()
            queue.taken()
            assertArrayEquals(codec.label, byteArrayOf(0, 0, 0, 0, 0, 0, 0, 7) + key, payload)

            // Room again, but the chain is broken.
            assertEquals(codec.label, VideoOffer.DROPPED, queue.offer(unit(9, stream.delta)))
            assertEquals(codec.label, VideoOffer.QUEUED, queue.offer(unit(10, key)))
            assertEquals(codec.label, 1, queue.size)
        }
    }
}
