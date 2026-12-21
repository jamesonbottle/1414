package io.github.jamesonbottle.screenshare.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.jamesonbottle.screenshare.App

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val controller = (application as App).sessionController

    val state = controller.state

    fun start(host: String, port: Int) = controller.start(host, port)

    fun stop() = controller.stop()
}
