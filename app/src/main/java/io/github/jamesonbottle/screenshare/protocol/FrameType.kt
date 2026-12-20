package io.github.jamesonbottle.screenshare.protocol

object FrameType {
    const val HELLO = 0x01
    const val ACCEPT = 0x02
    const val REJECT = 0x03
    const val VIDEO = 0x04
    const val REQUEST_KEYFRAME = 0x05
    const val BYE = 0x06
    const val POINTER = 0x07
    const val SCROLL = 0x08
    const val NAV = 0x09

    // 0x0A..0x1F are reserved (audio, later); a v1 peer treats them as a protocol error.
    fun isKnown(type: Int): Boolean = type in HELLO..NAV
}
