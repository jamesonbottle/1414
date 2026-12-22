package io.github.jamesonbottle.screenshare.ui

import android.app.Application
import android.content.Intent
import android.net.nsd.NsdManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.jamesonbottle.screenshare.App
import io.github.jamesonbottle.screenshare.encode.SettingsStore
import io.github.jamesonbottle.screenshare.encode.StreamSettings
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.encode.VideoEncoders
import io.github.jamesonbottle.screenshare.net.FoundPc
import io.github.jamesonbottle.screenshare.net.PcDiscovery
import io.github.jamesonbottle.screenshare.net.answering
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

    private val store = SettingsStore(application)

    val videoCodecs = VideoEncoders.available

    // Resolution, bitrate and fps: saved on every change, read when a session starts.
    // A saved codec this phone cannot encode falls back to H.264.
    var settings by mutableStateOf(
        store.load().let { if (it.videoCodec in videoCodecs) it else it.copy(videoCodec = VideoCodec.H264) },
    )
        private set

    fun change(new: StreamSettings) {
        settings = new
        store.save(new)
    }

    val state = controller.state
    val stats = controller.stats

    // Stops searching a few seconds after the screen leaves the foreground.
    val pcs: StateFlow<List<FoundPc>> = discoveryAllowed
        .flatMapLatest { allowed -> if (allowed) discovery.pcs().answering() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), emptyList())

    // Call once local network access is granted.
    fun allowDiscovery() {
        discoveryAllowed.value = true
    }

    // The encryption mode is the phone's choice; on at every app start, never persisted.
    val encrypted = MutableStateFlow(true)

    fun start(host: String, port: Int, encrypted: Boolean, resultCode: Int, data: Intent) {
        val source = app.screenSource(resultCode, data, allowInput = encrypted, settings) // no PC control without TLS
        controller.start(host, port, source, encrypted)
    }

    fun confirmUnencrypted(host: String, port: Int) = controller.confirmUnencrypted(host, port)

    fun cancelUnencrypted() = controller.cancelUnencrypted()

    fun stop() = controller.stop()

    private companion object {
        const val STOP_DELAY_MS = 5_000L
    }
}
