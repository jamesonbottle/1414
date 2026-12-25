package io.github.jamesonbottle.screenshare

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import io.github.jamesonbottle.screenshare.capture.CaptureSource
import io.github.jamesonbottle.screenshare.capture.PreparedCapture
import io.github.jamesonbottle.screenshare.capture.ScreenCaptureService
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.EncoderSelection
import io.github.jamesonbottle.screenshare.encode.StreamSettings
import io.github.jamesonbottle.screenshare.input.InputService
import io.github.jamesonbottle.screenshare.input.TouchInjector
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.session.SessionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.withContext

class App : Application() {
    val sessionController by lazy { SessionController(MainScope(), input = TouchInjector()) }

    // One session's capture, from a fresh projection consent. Call on the main thread.
    // allowInput: false on a plaintext link; Hello `input` also needs the accessibility service running.
    fun screenSource(resultCode: Int, data: Intent, allowInput: Boolean, settings: StreamSettings): CaptureSource {
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val config = EncoderConfig.forDisplay(bounds.width(), bounds.height(), settings)
        // Refusing the permission shares the screen without audio.
        val mayRecord = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val audio = if (mayRecord) AudioConfig.from(settings) else null
        return CaptureSource {
            // Opens codecs to try them, so not on the main thread.
            val encoder = withContext(Dispatchers.Default) { EncoderSelection.choose(config) }
            val name = Build.MODEL.filterNot { it.isISOControl() }
                .take(HelloMessage.MAX_NAME_LENGTH)
                .ifBlank { "Android phone" }
            val hello = HelloMessage.create(
                name,
                config.codec,
                config.width,
                config.height,
                config.fps,
                input = allowInput && InputService.instance != null,
                audio = audio,
            )
            PreparedCapture(hello) { sink ->
                ScreenCaptureService.start(this@App, encoder, audio, resultCode, data, sink)
            }
        }
    }
}
