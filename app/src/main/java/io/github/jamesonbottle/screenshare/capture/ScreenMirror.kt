package io.github.jamesonbottle.screenshare.capture

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.ScreenEncoder

// One running capture: projection → virtual display → encoder. Built whole or not at all.
// Main thread only, except requestKeyframe. Needs a running mediaProjection foreground service.
class ScreenMirror(
    context: Context,
    config: EncoderConfig,
    resultCode: Int,
    data: Intent,
    sink: CaptureSink,
) {
    private val main = Handler(Looper.getMainLooper())
    private val projection: MediaProjection = checkNotNull(
        context.getSystemService(MediaProjectionManager::class.java).getMediaProjection(resultCode, data),
    ) { "no projection" }
    private val callback = object : MediaProjection.Callback() {
        // Screen lock or the status-bar chip.
        override fun onStop() = sink.onEnded(null)
    }
    private var encoder: ScreenEncoder? = null
    private var display: VirtualDisplay? = null

    init {
        try {
            projection.registerCallback(callback, main) // required before createVirtualDisplay
            val created = ScreenEncoder(
                config,
                onAccessUnit = sink::onAccessUnit,
                onInfo = sink::onEncoder,
                onError = { message -> main.post { sink.onEnded(message) } },
            )
            encoder = created
            display = projection.createVirtualDisplay(
                "ScreenShare",
                config.width,
                config.height,
                context.resources.configuration.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                created.surface,
                null,
                null,
            )
            created.start()
        } catch (e: Exception) {
            release()
            throw e
        }
    }

    fun requestKeyframe() {
        encoder?.requestKeyframe()
    }

    // Safe to call twice. The display goes first: it draws into the encoder's surface.
    fun release() {
        display?.release()
        display = null
        encoder?.release()
        encoder = null
        projection.unregisterCallback(callback)
        projection.stop()
    }
}
