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
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val pcs by viewModel.pcs.collectAsStateWithLifecycle()
                val control by viewModel.control.collectAsStateWithLifecycle()
                val withLocalNetwork = rememberLocalNetworkGate()
                LaunchedEffect(Unit) { withLocalNetwork { viewModel.allowDiscovery() } }
                val askCapture = rememberProjectionConsent(viewModel::start)
                val manualEncrypted by viewModel.manualEncrypted.collectAsStateWithLifecycle()
                val connect = { host: String, port: Int, encrypted: Boolean ->
                    withLocalNetwork {
                        viewModel.allowDiscovery()
                        askCapture(host, port, encrypted)
                    }
                }
                MainScreen(
                    state = state,
                    stats = stats,
                    settings = settings,
                    onSettings = { viewModel.settings.value = it },
                    pcs = pcs,
                    onStart = { host, port, encrypted ->
                        if (encrypted) connect(host, port, true) else viewModel.confirmUnencrypted(host, port)
                    },
                    manualEncrypted = manualEncrypted,
                    onManualEncrypted = { viewModel.manualEncrypted.value = it },
                    onConfirmUnencrypted = { host, port -> connect(host, port, false) },
                    onCancelUnencrypted = viewModel::cancelUnencrypted,
                    onStop = viewModel::stop,
                    control = control,
                    inputServiceOn = inputServiceOn,
                    onControl = viewModel::setControl,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                )
            }
        }
    }
}
