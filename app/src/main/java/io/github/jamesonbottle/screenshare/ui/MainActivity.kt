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
                val pcs by viewModel.pcs.collectAsStateWithLifecycle()
                val control by viewModel.control.collectAsStateWithLifecycle()
                val withLocalNetwork = rememberLocalNetworkGate()
                LaunchedEffect(Unit) { withLocalNetwork { viewModel.allowDiscovery() } }
                val askCapture = rememberProjectionConsent(viewModel::start)
                MainScreen(
                    state = state,
                    pcs = pcs,
                    onStart = { host, port ->
                        withLocalNetwork {
                            viewModel.allowDiscovery()
                            askCapture(host, port)
                        }
                    },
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
