package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ProtocolException

class StreamSenderTest {
    private val idr = byteArrayOf(0, 0, 0, 1, 0x65, 1)
    private val delta = byteArrayOf(0, 0, 0, 1, 0x41, 2)

    private fun frames(vararg types: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        types.forEach { FrameCodec.write(DataOutputStream(bytes), it) }
        return bytes.toByteArray()
    }

    private fun sender(incoming: ByteArray = ByteArray(0), capacity: Int = 30) =
        StreamSender(ByteArrayInputStream(incoming), ByteArrayOutputStream(), Dispatchers.Unconfined, capacity)

    @Test
    fun dropsEverythingBeforeTheFirstIdr() {
        val sender = sender()
        assertEquals(VideoOffer.BROKE_CHAIN, sender.offerVideo(0, delta))
        assertEquals(VideoOffer.DROPPED, sender.offerVideo(1, delta))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(2, idr))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(3, delta))
    }

    @Test
    fun afterAFullQueueDropsUntilTheNextIdr() = runBlocking {
        val out = ByteArrayOutputStream()
        // REQUEST_KEYFRAME then BYE; the queue holds one frame.
        val sender = StreamSender(
            ByteArrayInputStream(frames(FrameType.REQUEST_KEYFRAME, FrameType.BYE)), out, Dispatchers.Unconfined, 1,
        )
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(7, idr))
        assertEquals(VideoOffer.BROKE_CHAIN, sender.offerVideo(8, delta))

        var keyframeRequests = 0
        sender.run(onKeyframeRequest = { keyframeRequests++ }) // drains the queue
        assertEquals(1, keyframeRequests)
        val sent = FrameCodec.read(DataInputStream(ByteArrayInputStream(out.toByteArray())))!!
        assertEquals(FrameType.VIDEO, sent.type)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 7) + idr, sent.payload)

        assertEquals("room again, but the chain is broken", VideoOffer.DROPPED, sender.offerVideo(9, delta))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(10, idr))
    }

    @Test
    fun countsOffersDropsSendsAndKeyframeRequests() = runBlocking {
        val sender = sender(frames(FrameType.REQUEST_KEYFRAME, FrameType.BYE), capacity = 1)
        sender.offerVideo(0, idr)
        sender.offerVideo(1, delta) // full
        assertEquals(SenderCounters(offered = 2, dropped = 1, queued = 1), sender.counters())

        sender.run(onKeyframeRequest = {}) // drains the queue
        assertEquals(
            SenderCounters(offered = 2, sent = 1, sentBytes = idr.size.toLong(), dropped = 1, keyframeRequests = 1),
            sender.counters(),
        )
    }

    @Test
    fun aFailedWriteClosesTheConnectionAndIsThrown() {
        var closed = false
        val input = object : InputStream() {
            override fun read(): Int = if (closed) throw IOException("closed") else -1
            override fun close() {
                closed = true
            }
        }
        val output = object : OutputStream() {
            override fun write(b: Int): Unit = throw IOException("broken")
        }
        val sender = StreamSender(input, output, Dispatchers.Unconfined)
        sender.offerVideo(0, idr)

        val error = assertThrows(IOException::class.java) { runBlocking { sender.run(onKeyframeRequest = {}) } }
        assertEquals("broken", error.message)
        assertTrue(closed)
    }

    @Test
    fun queuedAudioGoesOutBeforeQueuedVideo() = runBlocking {
        val out = ByteArrayOutputStream()
        val sender = StreamSender(ByteArrayInputStream(frames(FrameType.BYE)), out, Dispatchers.Unconfined)
        sender.offerVideo(1, idr)
        sender.offerAudio(2, byteArrayOf(9))
        sender.run(onKeyframeRequest = {})

        val written = DataInputStream(ByteArrayInputStream(out.toByteArray()))
        val first = FrameCodec.read(written)!!
        assertEquals(FrameType.AUDIO, first.type)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 2, 9), first.payload)
        assertEquals(FrameType.VIDEO, FrameCodec.read(written)!!.type)
    }

    @Test
    fun nothingIsWrittenAfterBye() = runBlocking {
        val out = ByteArrayOutputStream()
        val sender = StreamSender(ByteArrayInputStream(frames(FrameType.BYE)), out, Dispatchers.Unconfined)
        sender.sayBye()
        sender.offerVideo(0, idr)
        sender.run(onKeyframeRequest = {})

        assertArrayEquals(frames(FrameType.BYE), out.toByteArray())
    }

    @Test
    fun decision() = runBlocking {
        assertEquals(VideoCodec.H264, sender(frames(FrameType.ACCEPT)).awaitDecision())
        assertNull(sender(frames(FrameType.REJECT)).awaitDecision())
        assertNull(sender(frames(FrameType.BYE)).awaitDecision())
        assertThrows(EOFException::class.java) { runBlocking { sender().awaitDecision() } }
        assertThrows(ProtocolException::class.java) {
            runBlocking { sender(frames(FrameType.VIDEO)).awaitDecision() }
        }
        Unit
    }

    @Test
    fun decodesControlFramesAndRejectsUnexpectedOnes() = runBlocking {
        val incoming = ByteArrayOutputStream().also {
            val out = DataOutputStream(it)
            FrameCodec.write(out, FrameType.POINTER, byteArrayOf(0, 0, 1, 0, 2))
            FrameCodec.write(out, FrameType.SCROLL, byteArrayOf(0, 3, 0, 4, -1, -5))
            FrameCodec.write(out, FrameType.NAV, byteArrayOf(1))
            FrameCodec.write(out, FrameType.BYE)
        }.toByteArray()
        val received = mutableListOf<InputMessage>()
        sender(incoming).run(onKeyframeRequest = {}, onInput = { received += it })
        assertEquals(
            listOf(InputMessage.Pointer(0, 1, 2), InputMessage.Scroll(3, 4, -5), InputMessage.Nav(1)),
            received,
        )

        assertThrows(ProtocolException::class.java) {
            runBlocking { sender(frames(FrameType.ACCEPT)).run(onKeyframeRequest = {}) }
        }
        // A control frame with the wrong length ends the session.
        assertThrows(ProtocolException::class.java) {
            runBlocking { sender(frames(FrameType.POINTER)).run(onKeyframeRequest = {}) }
        }
        Unit
    }

    // A sender that has sent its Hello and gets Accept with this payload.
    private fun offered(hevc: Boolean, payload: ByteArray): StreamSender {
        val accept = ByteArrayOutputStream()
        FrameCodec.write(DataOutputStream(accept), FrameType.ACCEPT, payload)
        val sender = sender(accept.toByteArray())
        runBlocking { sender.sendHello(HelloMessage.create("Pixel 9", 1920, 1080, 30, false, hevc = hevc)) }
        return sender
    }

    @Test
    fun acceptNamesTheCodec() = runBlocking {
        assertEquals(VideoCodec.H264, offered(true, ByteArray(0)).awaitDecision())
        assertEquals(VideoCodec.HEVC, offered(true, byteArrayOf(1)).awaitDecision())
        for ((hevc, payload) in listOf(false to byteArrayOf(1), true to byteArrayOf(2), true to byteArrayOf(1, 1))) {
            assertThrows(ProtocolException::class.java) { runBlocking { offered(hevc, payload).awaitDecision() } }
        }
        Unit
    }

    @Test
    fun anHevcSessionStartsAtAnHevcKeyframe() = runBlocking {
        val sender = offered(true, byteArrayOf(1))
        sender.awaitDecision()

        assertEquals(VideoOffer.BROKE_CHAIN, sender.offerVideo(0, idr)) // H.264 bytes are no HEVC keyframe
        assertEquals(VideoOffer.DROPPED, sender.offerVideo(1, byteArrayOf(0, 0, 0, 1, 0x02, 1)))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(2, byteArrayOf(0, 0, 0, 1, 0x26, 1)))
    }
}
