package io.github.jamesonbottle.screenshare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jamesonbottle.screenshare.R
import io.github.jamesonbottle.screenshare.net.FoundPc
import io.github.jamesonbottle.screenshare.session.SessionState
import io.github.jamesonbottle.screenshare.stats.VideoStats

@Composable
fun MainScreen(
    state: SessionState,
    stats: VideoStats?,
    video: VideoForm,
    onVideo: (VideoForm) -> Unit,
    pcs: List<FoundPc>,
    onStart: (String, Int, Boolean) -> Unit,
    onStop: () -> Unit,
    control: Boolean,
    inputServiceOn: Boolean,
    onControl: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    manualEncrypted: Boolean,
    onManualEncrypted: (Boolean) -> Unit,
    onConfirmUnencrypted: (String, Int) -> Unit,
    onCancelUnencrypted: () -> Unit,
) {
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    val portNumber = port.toIntOrNull()?.takeIf { it in 1..65535 }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            is SessionState.Idle, is SessionState.Error -> {
                VideoSection(video, onVideo)
                val videoReady = video.choice() != null
                Text(stringResource(if (pcs.isEmpty()) R.string.searching else R.string.pcs_found))
                pcs.forEach { pc ->
                    OutlinedButton(
                        onClick = { onStart(pc.host, pc.port, pc.encrypted) },
                        enabled = videoReady,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (pc.encrypted) pc.name else stringResource(R.string.pc_unencrypted, pc.name)) }
                }
                Text(stringResource(R.string.manual_title), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it.trim() },
                    label = { Text(stringResource(R.string.host_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text(stringResource(R.string.port_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.encrypted_switch))
                    Switch(checked = manualEncrypted, onCheckedChange = onManualEncrypted)
                }
                Button(
                    onClick = { portNumber?.let { onStart(host, it, manualEncrypted) } },
                    enabled = videoReady && host.isNotEmpty() && portNumber != null,
                ) { Text(stringResource(R.string.start)) }
                if (state is SessionState.Error) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is SessionState.ConfirmUnencrypted -> {
                Text(stringResource(R.string.unencrypted_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.unencrypted_message), color = MaterialTheme.colorScheme.error)
                Button(onClick = { onConfirmUnencrypted(state.host, state.port) }) {
                    Text(stringResource(R.string.unencrypted_connect))
                }
                OutlinedButton(onClick = onCancelUnencrypted) { Text(stringResource(R.string.cancel)) }
            }
            is SessionState.Connecting -> Text(stringResource(R.string.connecting))
            is SessionState.WaitingForAllow -> Text(stringResource(R.string.waiting_allow))
            is SessionState.ConfirmCode -> {
                Text(stringResource(R.string.confirm_code))
                Text(state.code, style = MaterialTheme.typography.displayLarge)
            }
            is SessionState.Streaming -> {
                Text(stringResource(R.string.connected))
                if (!state.encrypted) {
                    Text(stringResource(R.string.unencrypted_title), color = MaterialTheme.colorScheme.error)
                }
                stats?.let { StatsSection(it) }
            }
        }
        ControlSection(control, inputServiceOn, onControl, onOpenAccessibilitySettings)
        if (state !is SessionState.Idle && state !is SessionState.Error &&
            state !is SessionState.ConfirmUnencrypted
        ) {
            Button(onClick = onStop) { Text(stringResource(R.string.stop)) }
        }
    }
}

@Composable
private fun StatsSection(stats: VideoStats) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val style = MaterialTheme.typography.bodySmall
        val encoder = stats.encoder
        if (encoder == null) {
            Text(stringResource(R.string.stats_no_encoder), style = style)
        } else {
            val kind = stringResource(if (encoder.hardware) R.string.stats_hardware else R.string.stats_software)
            Text(stringResource(R.string.stats_encoder, encoder.name, kind), style = style)
            Text(
                stringResource(
                    R.string.stats_picture,
                    encoder.width,
                    encoder.height,
                    encoder.targetBitrate / 1e6,
                    stats.actualBitrate / 1e6,
                ),
                style = style,
            )
        }
        Text(stringResource(R.string.stats_frames, stats.encodedFps, stats.sentFps), style = style)
        Text(
            stringResource(R.string.stats_problems, stats.dropped, stats.keyframeRequests, stats.queued),
            style = style,
        )
    }
}

// Per-session consent for PC control; the switch works only while the accessibility service is on.
@Composable
private fun ControlSection(
    control: Boolean,
    inputServiceOn: Boolean,
    onControl: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.input_allow_control))
        Switch(checked = control && inputServiceOn, onCheckedChange = onControl, enabled = inputServiceOn)
    }
    if (!inputServiceOn) {
        OutlinedButton(onClick = onOpenAccessibilitySettings) {
            Text(stringResource(R.string.input_open_settings))
        }
    }
}
