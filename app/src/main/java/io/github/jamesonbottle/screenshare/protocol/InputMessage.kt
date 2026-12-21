package io.github.jamesonbottle.screenshare.protocol

import java.net.ProtocolException
import java.nio.ByteBuffer

// PC → phone control frames (PROTOCOL.md 07-09). Coordinates are u16 over the video frame, kept as Int 0..65535.
sealed class InputMessage {
    data class Pointer(val action: Int, val x: Int, val y: Int) : InputMessage()

    // dy is a signed fraction of the screen height on the 65535 scale; dy > 0 = finger moves down.
    data class Scroll(val x: Int, val y: Int, val dy: Int) : InputMessage()

    data class Nav(val action: Int) : InputMessage()

    companion object {
        const val POINTER_DOWN = 0
        const val POINTER_MOVE = 1
        const val POINTER_UP = 2
        const val NAV_BACK = 0
        const val NAV_HOME = 1
        const val NAV_RECENTS = 2
        const val COORDINATE_MAX = 65535

        // ProtocolException: not a control frame, wrong payload length or unknown action.
        fun decode(type: Int, payload: ByteArray): InputMessage {
            val buffer = ByteBuffer.wrap(payload) // big-endian
            when (type) {
                FrameType.POINTER -> {
                    expectSize(type, payload, 5)
                    val action = buffer.get().toInt() and 0xFF
                    if (action !in POINTER_DOWN..POINTER_UP) throw ProtocolException("Unknown pointer action $action")
                    return Pointer(action, buffer.unsignedShort(), buffer.unsignedShort())
                }
                FrameType.SCROLL -> {
                    expectSize(type, payload, 6)
                    return Scroll(buffer.unsignedShort(), buffer.unsignedShort(), buffer.short.toInt())
                }
                FrameType.NAV -> {
                    expectSize(type, payload, 1)
                    val action = buffer.get().toInt() and 0xFF
                    if (action !in NAV_BACK..NAV_RECENTS) throw ProtocolException("Unknown nav action $action")
                    return Nav(action)
                }
                else -> throw ProtocolException("Frame type $type is not a control frame")
            }
        }

        private fun expectSize(type: Int, payload: ByteArray, size: Int) {
            if (payload.size != size) throw ProtocolException("Frame $type needs $size bytes, got ${payload.size}")
        }

        private fun ByteBuffer.unsignedShort(): Int = short.toInt() and 0xFFFF
    }
}
