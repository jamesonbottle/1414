package io.github.jamesonbottle.screenshare.protocol

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ProtocolException
import java.nio.ByteBuffer

object FrameCodec {
    const val HEADER_SIZE = 5
    const val MAX_PAYLOAD = 8 * 1024 * 1024

    // One write per frame; callers must not write to the same stream concurrently. Blocking: call off the main thread.
    fun write(out: DataOutputStream, type: Int, payload: ByteArray = ByteArray(0)) {
        require(FrameType.isKnown(type)) { "Unknown frame type $type" }
        require(payload.size <= MAX_PAYLOAD) { "Payload exceeds 8 MiB" }
        val bytes = ByteBuffer.allocate(HEADER_SIZE + payload.size)
            .put(type.toByte())
            .putInt(payload.size)
            .put(payload)
            .array()
        out.write(bytes)
        out.flush()
    }

    // null = peer closed cleanly between frames; EOFException = closed inside a frame;
    // ProtocolException = unknown type or payload over the cap.
    fun read(input: DataInputStream): Frame? {
        val type = input.read()
        if (type < 0) return null
        val length = input.readInt()
        if (!FrameType.isKnown(type)) {
            throw ProtocolException("Unknown frame type 0x%02X".format(type))
        }
        if (length < 0 || length > MAX_PAYLOAD) {
            throw ProtocolException("Frame payload of ${length.toLong() and 0xFFFFFFFFL} bytes exceeds the 8 MiB limit")
        }
        val payload = ByteArray(length)
        input.readFully(payload)
        return Frame(type, payload)
    }
}
