package io.github.jamesonbottle.screenshare

import android.app.Application
import android.content.Intent
import android.os.Build
import android.view.WindowManager
import io.github.jamesonbottle.screenshare.capture.Capture
import io.github.jamesonbottle.screenshare.capture.CaptureSink
import io.github.jamesonbottle.screenshare.capture.CaptureSource
import io.github.jamesonbottle.screenshare.capture.ScreenCaptureService
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.StreamSettings
import io.github.jamesonbottle.screenshare.input.InputService
import io.github.jamesonbottle.screenshare.input.TouchInjector
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.session.SessionController
import kotlinx.coroutines.MainScope

class App : Application() {
    val sessionController by lazy { SessionController(MainScope(), input = TouchInjector()) }

    // One session's capture, from a fresh projection consent.
    // allowInput: false on a plaintext link; Hello `input` also needs the accessibility service running.
    fun screenSource(resultCode: Int, data: Intent, allowInput: Boolean, settings: StreamSettings): CaptureSource {
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val config = EncoderConfig.forDisplay(bounds.width(), bounds.height(), settings)
        return object : CaptureSource {
            override fun hello(): HelloMessage {
                val name = Build.MODEL.filterNot { it.isISOControl() }
                    .take(HelloMessage.MAX_NAME_LENGTH)
                    .ifBlank { "Android phone" }
                return HelloMessage.create(name, config.width, config.height, config.fps, input = allowInput && InputService.instance != null)
            }

            override fun start(sink: CaptureSink): Capture =
                ScreenCaptureService.start(this@App, config, resultCode, data, sink)
        }
    }
}
