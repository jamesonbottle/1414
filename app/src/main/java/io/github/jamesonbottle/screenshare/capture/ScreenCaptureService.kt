package io.github.jamesonbottle.screenshare.capture

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.VideoEncoder

// Foreground service that owns the projection and the encoder. Everything here is on the main thread,
// except the encoder callbacks.
class ScreenCaptureService : Service() {
    // One capture, handed to the service by start().
    private class Request(
        val config: EncoderConfig,
        val resultCode: Int,
        val data: Intent,
        val sink: CaptureSink,
    ) : Capture {
        var stopped = false
        var service: ScreenCaptureService? = null

        @Volatile var encoder: VideoEncoder? = null

        override fun requestKeyframe() {
            encoder?.requestKeyframe()
        }

        override fun stop() {
            stopped = true
            // A service that has not started yet sees `stopped` and ends itself; stopping it
            // before startForeground would crash the app.
            service?.finish(this)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var request: Request? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var lastStartId = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        // Screen lock or the status-bar chip.
        override fun onStop() {
            request?.sink?.onEnded(null)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == CaptureNotification.ACTION_STOP) {
            val current = request
            if (current == null) stopSelf(startId) else current.sink.onEnded(null)
            return START_NOT_STICKY
        }
        val next = pending
        pending = null
        try {
            // Must come before getMediaProjection.
            startForeground(
                CaptureNotification.ID,
                CaptureNotification.build(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
            if (next == null || next.stopped) {
                if (request == null) stopSelf(startId)
            } else {
                begin(next)
            }
        } catch (e: Exception) {
            next?.sink?.onEnded("Screen capture failed: ${e.message}")
            release()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val current = request
        release()
        current?.sink?.onEnded(null)
    }

    private fun begin(next: Request) {
        release()
        request = next
        next.service = this
        val manager = getSystemService(MediaProjectionManager::class.java)
        val granted = checkNotNull(manager.getMediaProjection(next.resultCode, next.data)) { "no projection" }
        projection = granted
        granted.registerCallback(projectionCallback, main) // required before createVirtualDisplay
        val encoder = VideoEncoder(
            next.config,
            onAccessUnit = next.sink::onAccessUnit,
            onError = { message -> main.post { next.sink.onEnded(message) } },
        )
        next.encoder = encoder
        display = granted.createVirtualDisplay(
            "ScreenShare",
            next.config.width,
            next.config.height,
            resources.configuration.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            encoder.surface,
            null,
            null,
        )
        encoder.start()
    }

    private fun finish(finished: Request) {
        if (request !== finished) return
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun release() {
        display?.release()
        display = null
        request?.run {
            encoder?.release()
            encoder = null
            service = null
        }
        request = null
        projection?.run {
            unregisterCallback(projectionCallback)
            stop()
        }
        projection = null
    }

    companion object {
        private var pending: Request? = null

        // Main thread, while the app is in the foreground. resultCode and data are one fresh consent.
        fun start(context: Context, config: EncoderConfig, resultCode: Int, data: Intent, sink: CaptureSink): Capture {
            val request = Request(config, resultCode, data, sink)
            pending = request
            context.startForegroundService(Intent(context, ScreenCaptureService::class.java))
            return request
        }
    }
}
