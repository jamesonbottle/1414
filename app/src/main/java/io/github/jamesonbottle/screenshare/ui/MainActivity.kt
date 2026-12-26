package io.github.jamesonbottle.screenshare.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jamesonbottle.screenshare.capture.rememberProjectionConsent
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.input.InputService
import io.github.jamesonbottle.screenshare.ui.theme.ScreenShareTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var inputServiceOn by mutableStateOf(false)

    // The user turns the service on in system settings, so look again whenever the screen returns.
    override fun onResume() {
        super.onResume()
        inputServiceOn = InputService.instance != null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScreenShareTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val stats by viewModel.stats.collectAsStateWithLifecycle()
                val pcs by viewModel.pcs.collectAsStateWithLifecycle()
                val withLocalNetwork = rememberLocalNetworkGate()
                LaunchedEffect(Unit) { withLocalNetwork { viewModel.allowDiscovery() } }
                val askCapture = rememberProjectionConsent(viewModel::start)
                val encrypted by viewModel.encrypted.collectAsStateWithLifecycle()
                val connect = { host: String, port: Int, tls: Boolean ->
                    withLocalNetwork {
                        viewModel.allowDiscovery()
                        askCapture(host, port, tls)
                    }
                }
                val bounds = windowManager.maximumWindowMetrics.bounds
                val config = EncoderConfig.forDisplay(bounds.width(), bounds.height(), viewModel.settings)
                MainScreen(
                    settings = viewModel.settings,
                    config = config,
                    hevcAvailable = viewModel.hevcAvailable(config),
                    onSettings = viewModel::change,
                    state = state,
                    stats = stats,
                    pcs = pcs,
                    onStart = { host, port ->
                        if (encrypted) connect(host, port, true) else viewModel.confirmUnencrypted(host, port)
                    },
                    encrypted = encrypted,
                    onEncrypted = { viewModel.encrypted.value = it },
                    onConfirmUnencrypted = { host, port -> connect(host, port, false) },
                    onCancelUnencrypted = viewModel::cancelUnencrypted,
                    onStop = viewModel::stop,
                    inputServiceOn = inputServiceOn,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                )
            }
        }
    }
}
