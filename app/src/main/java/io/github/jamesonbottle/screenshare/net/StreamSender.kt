package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage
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
private const val ACCEPT_HEVC: Byte = 1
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
    @Volatile private var offeredHevc = false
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
        offeredHevc = hello.hevc
        write(FrameType.HELLO, hello.toJson())
    }

    // The codec the PC accepted; null = Reject or Bye. Video offered afterwards is read as that codec.
    suspend fun awaitDecision(): VideoCodec? = withContext(io) {
        val frame = FrameCodec.read(input) ?: throw EOFException("The PC closed the connection")
        when (frame.type) {
            FrameType.ACCEPT -> accepted(frame.payload).also(video::use)
            FrameType.REJECT, FrameType.BYE -> null
            else -> throw ProtocolException("Unexpected frame ${frame.type} before Accept")
        }
    }

    // Accept: empty = H.264; the byte 01 = HEVC, allowed only if Hello offered it.
    private fun accepted(payload: ByteArray): VideoCodec = when {
        payload.isEmpty() -> VideoCodec.H264
        offeredHevc && payload.size == 1 && payload[0] == ACCEPT_HEVC -> VideoCodec.HEVC
        else -> throw ProtocolException("The PC accepted with a codec that was not offered")
    }

    // Writes queued audio and video and reads the PC until it sends Bye or closes. Call after Accept.
    // Control frames are decoded here (IO thread) and handed to onInput; a malformed one ends the session.
    // A failure in either direction closes the connection, which releases the other, and is thrown.
    suspend fun run(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit = {}): Unit = coroutineScope {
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
        val saidBye = try {
            withContext(io) { readLoop(onKeyframeRequest, onInput) }
        } catch (e: IOException) {
            disconnect()
            writer.cancelAndJoin()
            throw writeError ?: e
        }
        writer.cancelAndJoin()
        // After the PC's Bye a failed write is expected: it has stopped listening.
        if (!saidBye) writeError?.let { throw it }
    }

    // Never blocks. Any thread.
    fun offerVideo(ptsUs: Long, accessUnit: ByteArray): VideoOffer {
        offered.incrementAndGet()
        val result = video.offer(ptsUs, accessUnit)
        if (result != VideoOffer.QUEUED) dropped.incrementAndGet()
        return result
    }

    // Never blocks. Any thread. When the link lags, the oldest audio goes.
    fun offerAudio(ptsUs: Long, frame: ByteArray) {
        audio.trySend(ByteBuffer.allocate(PTS_SIZE.toInt() + frame.size).putLong(ptsUs).put(frame).array())
    }

    // Nothing is written after Bye.
    suspend fun sayBye(): Unit = withContext(io) {
        write(FrameType.BYE)
    }

    // true = ended by Bye, false = the PC closed.
    private fun readLoop(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit): Boolean {
        while (true) {
            val frame = FrameCodec.read(input) ?: return false
            when (frame.type) {
                FrameType.REQUEST_KEYFRAME -> {
                    keyframeRequests.incrementAndGet()
                    onKeyframeRequest()
                }
                FrameType.BYE -> return true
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

    private fun disconnect() {
        // Closing a socket stream closes the socket.
        runCatching { input.close() }
    }
}
