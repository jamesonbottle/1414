package io.github.jamesonbottle.screenshare.capture

import io.github.jamesonbottle.screenshare.encode.AccessUnit
import io.github.jamesonbottle.screenshare.encode.EncoderInfo
import io.github.jamesonbottle.screenshare.protocol.HelloMessage

// What one session needs from screen capture.
fun interface CaptureSource {
    // Called before anything is sent. Chooses the encoder off the main thread; throws when no encoder
    // can do what was asked.
    suspend fun prepare(): PreparedCapture
}

// A capture that is ready: what to announce, and how to start it once the PC has accepted.
class PreparedCapture(
    val hello: HelloMessage,
    // Main thread. The sink hears nothing that matters after stop().
    val start: (CaptureSink) -> Capture,
)

interface CaptureSink {
    // Encoder thread.
    fun onAccessUnit(unit: AccessUnit)

    // Audio encoder thread. One AAC frame with its ADTS header, or one Opus packet.
    fun onAudioFrame(ptsUs: Long, frame: ByteArray)

    // Any thread. The encoder in use; called again if its stream changes.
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
