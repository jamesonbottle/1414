package io.github.jamesonbottle.screenshare.capture

import io.github.jamesonbottle.screenshare.encode.EncoderInfo
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage

// What one session needs from screen capture.
interface CaptureSource {
    fun hello(): HelloMessage

    // Any thread. A control message in video frame coordinates → the screen's; null = drop it.
    fun toScreen(message: InputMessage): InputMessage? = message

    // Main thread. The sink hears nothing that matters after stop().
    fun start(sink: CaptureSink): Capture
}

interface CaptureSink {
    // Encoder thread.
    fun onAccessUnit(ptsUs: Long, accessUnit: ByteArray)

    // Any thread. The encoder in use; called again if its output format changes.
    fun onEncoder(info: EncoderInfo)

    // The capture ended by itself (null) or failed (message).
    fun onEnded(error: String?)
}

interface Capture {
    // Any thread.
    fun requestKeyframe()

    // Main thread, safe to call twice.
    fun stop()
}
