package io.github.jamesonbottle.screenshare.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jamesonbottle.screenshare.capture.rememberProjectionConsent
import io.github.jamesonbottle.screenshare.ui.theme.ScreenShareTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScreenShareTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val pcs by viewModel.pcs.collectAsStateWithLifecycle()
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
                )
            }
        }
    }
}
