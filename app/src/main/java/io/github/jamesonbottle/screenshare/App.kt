package io.github.jamesonbottle.screenshare

import android.app.Application
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import io.github.jamesonbottle.screenshare.capture.Capture
import io.github.jamesonbottle.screenshare.capture.CaptureSink
import io.github.jamesonbottle.screenshare.capture.CaptureSource
import io.github.jamesonbottle.screenshare.capture.ScreenCaptureService
import io.github.jamesonbottle.screenshare.encode.CaptureSettings
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.input.FrameMapping
import io.github.jamesonbottle.screenshare.input.InputService
import io.github.jamesonbottle.screenshare.input.TouchInjector
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import io.github.jamesonbottle.screenshare.session.SessionController
import kotlinx.coroutines.MainScope

class App : Application() {
    val sessionController by lazy { SessionController(MainScope(), input = TouchInjector()) }

    // One session's capture, from a fresh projection consent.
    // control: the "Allow PC control" switch; Hello `input` also needs the accessibility service running.
    fun screenSource(resultCode: Int, data: Intent, control: Boolean, settings: CaptureSettings): CaptureSource {
        val windows = getSystemService(WindowManager::class.java)
        val bounds = windows.maximumWindowMetrics.bounds
        val config = EncoderConfig.forDisplay(bounds.width(), bounds.height(), settings)
        return object : CaptureSource {
            override fun hello(): HelloMessage {
                val name = Build.MODEL.filterNot { it.isISOControl() }
                    .take(HelloMessage.MAX_NAME_LENGTH)
                    .ifBlank { "Android phone" }
                return HelloMessage.create(name, config.width, config.height, config.fps, input = control && InputService.instance != null)
            }

            // The screen as it is now, so that a rotated phone maps correctly.
            override fun toScreen(message: InputMessage): InputMessage? {
                val screen = windows.maximumWindowMetrics.bounds
                return FrameMapping(config.width, config.height, screen.width(), screen.height()).toScreen(message)
            }

            override fun start(sink: CaptureSink): Capture =
                ScreenCaptureService.start(this@App, config, resultCode, data, sink)
        }
    }
}
