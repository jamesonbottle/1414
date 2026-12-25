package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.AccessUnit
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

// Video frame payloads waiting to be written, always a decodable chain: it starts at a random access
// unit, and after a drop takes nothing until the next one.
class VideoQueue(capacity: Int) {
    private val channel = Channel<ByteArray>(capacity)
    private var waitingForRandomAccess = true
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
    fun offer(unit: AccessUnit): VideoOffer {
        if (!waitingForRandomAccess || unit.randomAccess) {
            val payload = ByteBuffer.allocate(8 + unit.data.size).putLong(unit.ptsUs).put(unit.data).array()
            waiting.incrementAndGet() // before the writer can take it
            if (channel.trySend(payload).isSuccess) {
                waitingForRandomAccess = false
                reported = false
                return VideoOffer.QUEUED
            }
            waiting.decrementAndGet()
            waitingForRandomAccess = true
        }
        if (reported) return VideoOffer.DROPPED
        reported = true
        return VideoOffer.BROKE_CHAIN
    }
}
