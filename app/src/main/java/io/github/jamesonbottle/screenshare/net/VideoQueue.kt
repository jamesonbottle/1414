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

// Video frame payloads waiting to be written. Starts at a keyframe; after a drop everything is discarded
// until the next keyframe, so the PC never gets a broken chain.
class VideoQueue(capacity: Int) {
    private val channel = Channel<ByteArray>(capacity)
    private var codec = VideoCodec.H264
    private var waitingForKeyframe = true
    private var reported = false

    val payloads: ReceiveChannel<ByteArray> get() = channel

    private val waiting = AtomicInteger()

    // Frames queued and not yet taken by the writer.
    val size: Int get() = waiting.get()

    // The writer calls this for every payload it takes.
    fun taken() {
        waiting.decrementAndGet()
    }

    // The session's codec, once the PC has answered. Before the first offer.
    @Synchronized
    fun use(codec: VideoCodec) {
        this.codec = codec
    }

    // Never blocks.
    @Synchronized
    fun offer(ptsUs: Long, accessUnit: ByteArray): VideoOffer {
        if (!waitingForKeyframe || NalUnits.hasKeyframe(accessUnit, codec)) {
            val payload = ByteBuffer.allocate(8 + accessUnit.size).putLong(ptsUs).put(accessUnit).array()
            waiting.incrementAndGet() // before the writer can take it
            if (channel.trySend(payload).isSuccess) {
                waitingForKeyframe = false
                reported = false
                return VideoOffer.QUEUED
            }
            waiting.decrementAndGet()
            waitingForKeyframe = true
        }
        if (reported) return VideoOffer.DROPPED
        reported = true
        return VideoOffer.BROKE_CHAIN
    }
}
