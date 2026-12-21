package io.github.jamesonbottle.screenshare

import android.app.Application
import android.os.Build
import android.view.WindowManager
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.session.SessionController
import kotlinx.coroutines.MainScope

class App : Application() {
    val sessionController by lazy { SessionController(MainScope(), ::newHello) }

    // Size and fps move to EncoderConfig in M4.
    private fun newHello(): HelloMessage {
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val name = Build.MODEL.filterNot { it.isISOControl() }
            .take(HelloMessage.MAX_NAME_LENGTH)
            .ifBlank { "Android phone" }
        return HelloMessage.create(name, bounds.width(), bounds.height(), fps = 30, input = false)
    }
}
