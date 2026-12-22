package io.github.jamesonbottle.screenshare.input

import io.github.jamesonbottle.screenshare.protocol.InputMessage

// Where control frames from the PC end up. Main thread only.
interface InputSink {
    // The size of the video frame the control coordinates refer to; set before the first message.
    fun setFrame(width: Int, height: Int)

    fun handle(message: InputMessage)

    // Finishes an open touch so no finger stays down.
    fun release()
}
