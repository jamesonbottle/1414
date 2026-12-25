package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.AccessUnit
import io.github.jamesonbottle.screenshare.protocol.ByeReason
import io.github.jamesonbottle.screenshare.protocol.Frame
import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import io.github.jamesonbottle.screenshare.protocol.RejectReason
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ProtocolException
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

private const val PTS_SIZE = 8L
private const val AUDIO_CAPACITY = 16 // about a third of a second; older audio is not worth sending

// One connection, phone side. The owner closes the socket; that also ends any blocked read or write.
class StreamSender(
    input: InputStream,
    output: OutputStream,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    capacity: Int = 30,
) {
    private val input = DataInputStream(input)
    private val output = DataOutputStream(output)
    private val writeLock = Any()
    private val video = VideoQueue(capacity)
    private val audio = Channel<ByteArray>(AUDIO_CAPACITY, BufferOverflow.DROP_OLDEST)
    private var byeSent = false // guarded by writeLock
    private val offered = AtomicLong()
    private val sent = AtomicLong()
    private val sentBytes = AtomicLong()
    private val dropped = AtomicLong()
    private val keyframeRequests = AtomicLong()

    // Any thread.
    fun counters() = SenderCounters(
        offered.get(), sent.get(), sentBytes.get(), dropped.get(), keyframeRequests.get(), video.size,
    )

    suspend fun sendHello(hello: HelloMessage): Unit = withContext(io) {
        write(FrameType.HELLO, hello.toJson())
    }

    // null = Accept, otherwise why the PC refused.
    suspend fun awaitDecision(): RejectReason? = withContext(io) {
        val frame = FrameCodec.read(input) ?: throw EOFException("The PC closed the connection")
        when (frame.type) {
            FrameType.ACCEPT -> {
                if (frame.payload.isNotEmpty()) throw ProtocolException("Accept has a payload")
                null
            }
            FrameType.REJECT -> RejectReason.fromCode(frame.reasonCode())
                ?: throw ProtocolException("Unknown reject reason")
            else -> throw ProtocolException("Unexpected frame ${frame.type} before Accept")
        }
    }

    // Writes queued audio and video and reads the PC until it sends Bye or closes. Call after Accept.
    // Returns the reason in the PC's Bye, or null when the PC closed without one.
    // Control frames are decoded here (IO thread) and handed to onInput; a malformed one ends the session.
    // A failure in either direction closes the connection, which releases the other, and is thrown.
    suspend fun run(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit = {}): ByeReason? = coroutineScope {
        var writeError: IOException? = null
        val writer = launch(io) {
            try {
                while (true) {
                    // select takes the first ready clause, so audio never waits behind queued video.
                    select<Unit> {
                        audio.onReceive { write(FrameType.AUDIO, it) }
                        video.payloads.onReceive { payload ->
                            video.taken()
                            if (write(FrameType.VIDEO, payload)) {
                                sent.incrementAndGet()
                                sentBytes.addAndGet(payload.size - PTS_SIZE)
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                writeError = e
                disconnect()
            }
        }
        val bye = try {
            withContext(io) { readLoop(onKeyframeRequest, onInput) }
        } catch (e: IOException) {
            disconnect()
            writer.cancelAndJoin()
            throw writeError ?: e
        }
        writer.cancelAndJoin()
        // After the PC's Bye a failed write is expected: it has stopped listening.
        if (bye == null) writeError?.let { throw it }
        bye
    }

    // Never blocks. Any thread.
    fun offerVideo(unit: AccessUnit): VideoOffer {
        offered.incrementAndGet()
        val result = video.offer(unit)
        if (result != VideoOffer.QUEUED) dropped.incrementAndGet()
        return result
    }

    // Never blocks. Any thread. When the link lags, the oldest audio goes.
    fun offerAudio(ptsUs: Long, frame: ByteArray) {
        audio.trySend(ByteBuffer.allocate(PTS_SIZE.toInt() + frame.size).putLong(ptsUs).put(frame).array())
    }

    // Nothing is written after Bye.
    suspend fun sayBye(reason: ByeReason): Unit = withContext(io) {
        write(FrameType.BYE, byteArrayOf(reason.code.toByte()))
    }

    // The reason in the PC's Bye, or null = the PC closed.
    private fun readLoop(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit): ByeReason? {
        while (true) {
            val frame = FrameCodec.read(input) ?: return null
            when (frame.type) {
                FrameType.REQUEST_KEYFRAME -> {
                    keyframeRequests.incrementAndGet()
                    onKeyframeRequest()
                }
                FrameType.BYE -> {
                    val reason = ByeReason.fromCode(frame.reasonCode())
                    if (reason != ByeReason.NORMAL && reason != ByeReason.DECODER_FAILED) {
                        throw ProtocolException("Unknown bye reason")
                    }
                    return reason
                }
                FrameType.POINTER, FrameType.SCROLL, FrameType.NAV ->
                    onInput(InputMessage.decode(frame.type, frame.payload))
                else -> throw ProtocolException("Unexpected frame ${frame.type} from the PC")
            }
        }
    }

    // false = not written, because Bye already went out.
    private fun write(type: Int, payload: ByteArray = ByteArray(0)): Boolean {
        synchronized(writeLock) {
            if (byeSent) return false
            FrameCodec.write(output, type, payload)
            byeSent = type == FrameType.BYE
            return true
        }
    }

    // The one-byte payload of Reject and Bye.
    private fun Frame.reasonCode(): Int {
        if (payload.size != 1) throw ProtocolException("Frame $type needs a one byte reason")
        return payload[0].toInt() and 0xFF
    }

    private fun disconnect() {
        // Closing a socket stream closes the socket.
        runCatching { input.close() }
    }
}
