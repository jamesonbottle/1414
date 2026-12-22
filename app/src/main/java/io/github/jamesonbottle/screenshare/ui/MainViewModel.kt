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
    val stats = controller.stats

    // "Allow PC control": off at every app start, never persisted.
    val control = MutableStateFlow(false)

    // Frame rate, resolution and bitrate for the next session; defaults at every app start.
    val video = MutableStateFlow(VideoForm())

    // Stops searching a few seconds after the screen leaves the foreground.
    val pcs: StateFlow<List<FoundPc>> = discoveryAllowed
        .flatMapLatest { allowed -> if (allowed) discovery.pcs() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), emptyList())

    // Call once local network access is granted.
    fun allowDiscovery() {
        discoveryAllowed.value = true
    }

    // Manual host:port has no TXT record, so the phone has its own switch; on at every app start.
    val manualEncrypted = MutableStateFlow(true)

    fun start(host: String, port: Int, encrypted: Boolean, resultCode: Int, data: Intent) {
        val choice = video.value.choice() ?: return // the buttons are off while a field is wrong
        val allow = control.value && encrypted // no PC control without TLS
        controller.start(host, port, app.screenSource(resultCode, data, allow, choice), allow, encrypted)
    }

    fun confirmUnencrypted(host: String, port: Int) = controller.confirmUnencrypted(host, port)

    fun cancelUnencrypted() = controller.cancelUnencrypted()

    fun setControl(on: Boolean) {
        control.value = on
        controller.setControl(on)
    }

    fun stop() = controller.stop()

    private companion object {
        const val STOP_DELAY_MS = 5_000L
    }
}
