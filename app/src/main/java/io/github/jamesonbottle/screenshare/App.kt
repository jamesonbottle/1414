package io.github.jamesonbottle.screenshare

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import io.github.jamesonbottle.screenshare.capture.Capture
import io.github.jamesonbottle.screenshare.capture.CaptureSink
import io.github.jamesonbottle.screenshare.capture.CaptureSource
import io.github.jamesonbottle.screenshare.capture.ScreenCaptureService
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.HevcEncoderLookup
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.encode.VideoEncoding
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
        // Refusing the permission shares the screen without audio.
        val mayRecord = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val audio = if (mayRecord) AudioConfig.from(settings) else null
        return object : CaptureSource {
            // The HEVC encoder that was offered; null = only H.264 was.
            private var hevcEncoder: String? = null

            override fun hello(): HelloMessage {
                val name = Build.MODEL.filterNot { it.isISOControl() }
                    .take(HelloMessage.MAX_NAME_LENGTH)
                    .ifBlank { "Android phone" }
                // One size and fps serve both codecs: the PC may still answer H.264.
                hevcEncoder = if (settings.videoCodec == VideoCodec.HEVC) {
                    HevcEncoderLookup.find(config.width, config.height, config.fps)
                } else {
                    null
                }
                return HelloMessage.create(
                    name, config.width, config.height, config.fps,
                    input = allowInput && InputService.instance != null,
                    audio = audio,
                    hevc = hevcEncoder != null,
                )
            }

            override fun start(codec: VideoCodec, sink: CaptureSink): Capture {
                val video = VideoEncoding(codec, if (codec == VideoCodec.HEVC) hevcEncoder else null)
                return ScreenCaptureService.start(this@App, config, video, audio, resultCode, data, sink)
            }
        }
    }
}
