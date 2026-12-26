package io.github.jamesonbottle.screenshare.capture

import android.content.Intent
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.VideoEncoding

// One requested capture: carries the consent to the service and is the handle the session holds.
// The service fills in mirror and close. Main thread only, except requestKeyframe.
class CaptureTicket(
    val config: EncoderConfig,
    val video: VideoEncoding,
    val audio: AudioConfig?,
    val resultCode: Int,
    val data: Intent,
    val sink: CaptureSink,
) : Capture {
    var stopped = false
        private set

    @Volatile var mirror: ScreenMirror? = null

    // Set once the service is in the foreground; stopping it earlier would crash the app.
    var close: (() -> Unit)? = null

    override fun requestKeyframe() {
        mirror?.requestKeyframe()
    }

    // Before the service has started, it sees `stopped` and ends itself.
    override fun stop() {
        stopped = true
        close?.invoke()
    }
}
