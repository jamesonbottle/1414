package io.github.jamesonbottle.screenshare.capture

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.VideoEncoding

// Foreground service (type mediaProjection) that hosts one ScreenMirror at a time. Main thread.
class ScreenCaptureService : Service() {
    private var active: CaptureTicket? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == CaptureNotification.ACTION_STOP) {
            val ticket = active
            if (ticket == null) stopSelf(startId) else ticket.sink.onEnded(null)
            return START_NOT_STICKY
        }
        val ticket = pending
        pending = null
        try {
            // Must come before getMediaProjection, and must happen even for a stopped ticket.
            startForeground(
                CaptureNotification.ID,
                CaptureNotification.build(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
            if (ticket == null || ticket.stopped) {
                if (active == null) stopSelf(startId)
            } else {
                open(ticket)
            }
        } catch (e: Exception) {
            ticket?.sink?.onEnded("Screen capture failed: ${e.message}")
            discard()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val ticket = active
        discard()
        ticket?.sink?.onEnded(null)
    }

    private fun open(ticket: CaptureTicket) {
        discard()
        ticket.mirror = ScreenMirror(this, ticket.config, ticket.video, ticket.audio, ticket.resultCode, ticket.data, ticket.sink)
        ticket.close = { finish(ticket) }
        active = ticket
    }

    private fun finish(ticket: CaptureTicket) {
        if (active !== ticket) return
        discard()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun discard() {
        val ticket = active ?: return
        active = null
        ticket.close = null
        ticket.mirror?.release()
        ticket.mirror = null
    }

    companion object {
        private var pending: CaptureTicket? = null

        // Main thread, while the app is in the foreground. resultCode and data are one fresh consent.
        fun start(
            context: Context,
            config: EncoderConfig,
            video: VideoEncoding,
            audio: AudioConfig?,
            resultCode: Int,
            data: Intent,
            sink: CaptureSink,
        ): Capture {
            val ticket = CaptureTicket(config, video, audio, resultCode, data, sink)
            pending = ticket
            context.startForegroundService(Intent(context, ScreenCaptureService::class.java))
            return ticket
        }
    }
}
