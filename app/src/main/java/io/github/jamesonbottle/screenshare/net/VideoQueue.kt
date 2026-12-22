package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.NalUnits
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

enum class VideoOffer {
    QUEUED,
    DROPPED,

    // The first drop of an episode: ask the encoder for a keyframe.
    BROKE_CHAIN,
}

// Video frame payloads waiting to be written. Starts at an IDR; after a drop everything is discarded
// until the next IDR, so the PC never gets a broken chain.
class VideoQueue(capacity: Int, private val codec: VideoCodec = VideoCodec.H264) {
    private val channel = Channel<ByteArray>(capacity)
    private var waitingForIdr = true
    private var reported = false

    val payloads: ReceiveChannel<ByteArray> get() = channel

    private val waiting = AtomicInteger()

    // Frames queued and not yet taken by the writer.
    val size: Int get() = waiting.get()

    // The writer calls this for every payload it takes.
    fun taken() {
        waiting.decrementAndGet()
    }

    // Never blocks.
    @Synchronized
    fun offer(ptsUs: Long, accessUnit: ByteArray): VideoOffer {
        if (!waitingForIdr || NalUnits.hasKeyframe(accessUnit, codec)) {
            val payload = ByteBuffer.allocate(8 + accessUnit.size).putLong(ptsUs).put(accessUnit).array()
            waiting.incrementAndGet() // before the writer can take it
            if (channel.trySend(payload).isSuccess) {
                waitingForIdr = false
                reported = false
                return VideoOffer.QUEUED
            }
            waiting.decrementAndGet()
            waitingForIdr = true
        }
        if (reported) return VideoOffer.DROPPED
        reported = true
        return VideoOffer.BROKE_CHAIN
    }
}
