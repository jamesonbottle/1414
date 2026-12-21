package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.ProtocolException
import java.nio.ByteBuffer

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
    private val video = Channel<ByteArray>(capacity)
    private var waitingForIdr = true

    suspend fun sendHello(hello: HelloMessage) = withContext(io) { write(FrameType.HELLO, hello.toJson()) }

    // true = Accept; false = Reject or Bye.
    suspend fun awaitDecision(): Boolean = withContext(io) {
        val frame = FrameCodec.read(input) ?: throw EOFException("The PC closed the connection")
        when (frame.type) {
            FrameType.ACCEPT -> true
            FrameType.REJECT, FrameType.BYE -> false
            else -> throw ProtocolException("Unexpected frame ${frame.type} before Accept")
        }
    }

    // Writes queued video and reads the PC until it sends Bye or closes. Call after Accept.
    // Control frames are decoded here (IO thread) and handed to onInput; a malformed one ends the session.
    suspend fun run(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit = {}) = coroutineScope {
        val writer = launch(io) {
            for (payload in video) write(FrameType.VIDEO, payload)
        }
        withContext(io) { readLoop(onKeyframeRequest, onInput) }
        writer.cancelAndJoin()
    }

    // Never blocks. false = dropped; the caller then asks the encoder for a keyframe.
    // After a drop everything is discarded until the next IDR, so the PC never gets a broken chain.
    @Synchronized
    fun offerVideo(ptsUs: Long, accessUnit: ByteArray): Boolean {
        if (waitingForIdr && !isIdr(accessUnit)) return false
        val payload = ByteBuffer.allocate(8 + accessUnit.size).putLong(ptsUs).put(accessUnit).array()
        val queued = video.trySend(payload).isSuccess
        waitingForIdr = !queued
        return queued
    }

    suspend fun sayBye() = withContext(io) { write(FrameType.BYE) }

    private fun readLoop(onKeyframeRequest: () -> Unit, onInput: (InputMessage) -> Unit) {
        while (true) {
            val frame = FrameCodec.read(input) ?: return
            when (frame.type) {
                FrameType.REQUEST_KEYFRAME -> onKeyframeRequest()
                FrameType.BYE -> return
                FrameType.POINTER, FrameType.SCROLL, FrameType.NAV ->
                    onInput(InputMessage.decode(frame.type, frame.payload))
                else -> throw ProtocolException("Unexpected frame ${frame.type} from the PC")
            }
        }
    }

    private fun write(type: Int, payload: ByteArray = ByteArray(0)) {
        synchronized(writeLock) { FrameCodec.write(output, type, payload) }
    }

    // Annex B: look for a 00 00 01 start code followed by NAL type 5.
    private fun isIdr(data: ByteArray): Boolean {
        for (i in 0..data.size - 4) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() &&
                data[i + 3].toInt() and 0x1F == 5
            ) {
                return true
            }
        }
        return false
    }
}
