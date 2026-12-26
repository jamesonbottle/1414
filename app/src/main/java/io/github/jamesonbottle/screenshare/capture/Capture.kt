package io.github.jamesonbottle.screenshare.capture

import io.github.jamesonbottle.screenshare.encode.EncoderInfo
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.protocol.HelloMessage

// What one session needs from screen capture.
interface CaptureSource {
    fun hello(): HelloMessage

    // Main thread. codec = what the PC accepted. The sink hears nothing that matters after stop().
    fun start(codec: VideoCodec, sink: CaptureSink): Capture
}

interface CaptureSink {
    // Encoder thread.
    fun onAccessUnit(ptsUs: Long, accessUnit: ByteArray)

    // Audio encoder thread. One AAC frame with its ADTS header, or one Opus packet.
    fun onAudioFrame(ptsUs: Long, frame: ByteArray)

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
