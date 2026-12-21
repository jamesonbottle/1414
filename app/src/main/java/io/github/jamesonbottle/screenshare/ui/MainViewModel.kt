package io.github.jamesonbottle.screenshare.ui

import android.app.Application
import android.content.Intent
import android.net.nsd.NsdManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.jamesonbottle.screenshare.App
import io.github.jamesonbottle.screenshare.net.FoundPc
import io.github.jamesonbottle.screenshare.net.PcDiscovery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val controller = app.sessionController
    private val discovery = PcDiscovery(
        application.getSystemService(NsdManager::class.java),
        application.mainExecutor,
    )
    private val discoveryAllowed = MutableStateFlow(false)

    val state = controller.state

    // "Allow PC control": off at every app start, never persisted.
    val control = MutableStateFlow(false)

    // Stops searching a few seconds after the screen leaves the foreground.
    val pcs: StateFlow<List<FoundPc>> = discoveryAllowed
        .flatMapLatest { allowed -> if (allowed) discovery.pcs() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), emptyList())

    // Call once local network access is granted.
    fun allowDiscovery() {
        discoveryAllowed.value = true
    }

    fun start(host: String, port: Int, resultCode: Int, data: Intent) =
        controller.start(host, port, app.screenSource(resultCode, data, control.value), control.value)

    fun setControl(on: Boolean) {
        control.value = on
        controller.setControl(on)
    }

    fun stop() = controller.stop()

    private companion object {
        const val STOP_DELAY_MS = 5_000L
    }
}
