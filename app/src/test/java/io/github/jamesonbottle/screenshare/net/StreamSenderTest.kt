package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.encode.AccessUnit
import io.github.jamesonbottle.screenshare.protocol.ByeReason
import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import io.github.jamesonbottle.screenshare.protocol.RejectReason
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

    private fun key(pts: Long) = AccessUnit(pts, idr, randomAccess = true)

    private fun change(pts: Long) = AccessUnit(pts, delta, randomAccess = false)

    private fun frame(type: Int, vararg payload: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        FrameCodec.write(DataOutputStream(bytes), type, ByteArray(payload.size) { payload[it].toByte() })
        return bytes.toByteArray()
    }

    private fun bye(reason: Int = 0) = frame(FrameType.BYE, reason)

    private fun sender(incoming: ByteArray = ByteArray(0), capacity: Int = 30) =
        StreamSender(ByteArrayInputStream(incoming), ByteArrayOutputStream(), Dispatchers.Unconfined, capacity)

    @Test
    fun dropsEverythingBeforeTheFirstRandomAccessUnit() {
        val sender = sender()
        assertEquals(VideoOffer.BROKE_CHAIN, sender.offerVideo(change(0)))
        assertEquals(VideoOffer.DROPPED, sender.offerVideo(change(1)))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(key(2)))
        assertEquals(VideoOffer.QUEUED, sender.offerVideo(change(3)))
    }

    @Test
    fun countsOffersDropsSendsAndKeyframeRequests() = runBlocking {
        val out = ByteArrayOutputStream()
        val sender = StreamSender(
            ByteArrayInputStream(frame(FrameType.REQUEST_KEYFRAME) + bye()), out, Dispatchers.Unconfined, 1,
        )
        sender.offerVideo(key(7))
        sender.offerVideo(change(8)) // full
        assertEquals(SenderCounters(offered = 2, dropped = 1, queued = 1), sender.counters())

        var keyframeRequests = 0
        sender.run(onKeyframeRequest = { keyframeRequests++ }) // drains the queue

        assertEquals(1, keyframeRequests)
        val sent = FrameCodec.read(DataInputStream(ByteArrayInputStream(out.toByteArray())))!!
        assertEquals(FrameType.VIDEO, sent.type)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 7) + idr, sent.payload)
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
        sender.offerVideo(key(0))

        val error = assertThrows(IOException::class.java) { runBlocking { sender.run(onKeyframeRequest = {}) } }
        assertEquals("broken", error.message)
        assertTrue(closed)
    }

    @Test
    fun queuedAudioGoesOutBeforeQueuedVideo() = runBlocking {
        val out = ByteArrayOutputStream()
        val sender = StreamSender(ByteArrayInputStream(bye()), out, Dispatchers.Unconfined)
        sender.offerVideo(key(1))
        sender.offerAudio(2, byteArrayOf(9))
        sender.run(onKeyframeRequest = {})

        val written = DataInputStream(ByteArrayInputStream(out.toByteArray()))
        val first = FrameCodec.read(written)!!
        assertEquals(FrameType.AUDIO, first.type)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 2, 9), first.payload)
        assertEquals(FrameType.VIDEO, FrameCodec.read(written)!!.type)
    }

    @Test
    fun byeCarriesItsReasonAndNothingFollowsIt() = runBlocking {
        for (reason in listOf(ByeReason.NORMAL, ByeReason.CAPTURE_FAILED)) {
            val out = ByteArrayOutputStream()
            val sender = StreamSender(ByteArrayInputStream(bye()), out, Dispatchers.Unconfined)
            sender.sayBye(reason)
            sender.offerVideo(key(0))
            sender.run(onKeyframeRequest = {})

            assertArrayEquals(bye(reason.code), out.toByteArray())
        }
    }

    @Test
    fun acceptAndEveryRejectReason() = runBlocking {
        assertNull(sender(frame(FrameType.ACCEPT)).awaitDecision())
        for (reason in RejectReason.entries) {
            assertEquals(reason, sender(frame(FrameType.REJECT, reason.code)).awaitDecision())
        }
        assertEquals(listOf(1, 2, 3, 4, 5), RejectReason.entries.map { it.code })
    }

    @Test
    fun badAnswersAreErrors() {
        assertThrows(EOFException::class.java) { runBlocking { sender().awaitDecision() } }
        val bad = listOf(
            frame(FrameType.REJECT),
            frame(FrameType.REJECT, 0),
            frame(FrameType.REJECT, 6),
            frame(FrameType.REJECT, 1, 1),
            frame(FrameType.ACCEPT, 0),
            frame(FrameType.VIDEO),
            bye(),
        )
        for (incoming in bad) {
            assertThrows(ProtocolException::class.java) { runBlocking { sender(incoming).awaitDecision() } }
        }
    }

    @Test
    fun theReasonOfThePcsByeIsReturned() = runBlocking {
        assertEquals(ByeReason.NORMAL, sender(bye(0)).run(onKeyframeRequest = {}))
        assertEquals(ByeReason.DECODER_FAILED, sender(bye(1)).run(onKeyframeRequest = {}))
        assertNull("closed without Bye", sender().run(onKeyframeRequest = {}))
        // 2 is the phone's own reason; the PC never sends it.
        for (incoming in listOf(bye(2), bye(3), frame(FrameType.BYE))) {
            assertThrows(ProtocolException::class.java) {
                runBlocking { sender(incoming).run(onKeyframeRequest = {}) }
            }
        }
        Unit
    }

    @Test
    fun decodesControlFramesAndRejectsUnexpectedOnes() = runBlocking {
        val incoming = frame(FrameType.POINTER, 0, 0, 1, 0, 2) +
            frame(FrameType.SCROLL, 0, 3, 0, 4, -1, -5) +
            frame(FrameType.NAV, 1) +
            bye()
        val received = mutableListOf<InputMessage>()
        sender(incoming).run(onKeyframeRequest = {}, onInput = { received += it })
        assertEquals(
            listOf(InputMessage.Pointer(0, 1, 2), InputMessage.Scroll(3, 4, -5), InputMessage.Nav(1)),
            received,
        )

        assertThrows(ProtocolException::class.java) {
            runBlocking { sender(frame(FrameType.ACCEPT)).run(onKeyframeRequest = {}) }
        }
        // A control frame with the wrong length ends the session.
        assertThrows(ProtocolException::class.java) {
            runBlocking { sender(frame(FrameType.POINTER)).run(onKeyframeRequest = {}) }
        }
        Unit
    }
}
