package io.github.jamesonbottle.screenshare.net

import io.github.jamesonbottle.screenshare.protocol.FrameCodec
import io.github.jamesonbottle.screenshare.protocol.FrameType
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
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
        assertFalse(sender.offerVideo(0, delta))
        assertTrue(sender.offerVideo(1, idr))
        assertTrue(sender.offerVideo(2, delta))
    }

    @Test
    fun afterAFullQueueDropsUntilTheNextIdr() = runBlocking {
        val out = ByteArrayOutputStream()
        // REQUEST_KEYFRAME then BYE; the queue holds one frame.
        val sender = StreamSender(
            ByteArrayInputStream(frames(FrameType.REQUEST_KEYFRAME, FrameType.BYE)), out, Dispatchers.Unconfined, 1,
        )
        assertTrue(sender.offerVideo(7, idr))
        assertFalse(sender.offerVideo(8, delta))

        var keyframeRequests = 0
        sender.run(onKeyframeRequest = { keyframeRequests++ }) // drains the queue
        assertEquals(1, keyframeRequests)
        val sent = FrameCodec.read(DataInputStream(ByteArrayInputStream(out.toByteArray())))!!
        assertEquals(FrameType.VIDEO, sent.type)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 7) + idr, sent.payload)

        assertFalse("there is room again, but the chain is broken", sender.offerVideo(9, delta))
        assertTrue(sender.offerVideo(10, idr))
    }

    @Test
    fun decision() = runBlocking {
        assertTrue(sender(frames(FrameType.ACCEPT)).awaitDecision())
        assertFalse(sender(frames(FrameType.REJECT)).awaitDecision())
        assertFalse(sender(frames(FrameType.BYE)).awaitDecision())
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
}
