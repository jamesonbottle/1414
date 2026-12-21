package io.github.jamesonbottle.screenshare.input

import io.github.jamesonbottle.screenshare.protocol.InputMessage

// Where control frames from the PC end up. Main thread only.
interface InputSink {
    fun handle(message: InputMessage)

    // Finishes an open touch so no finger stays down.
    fun release()
}
