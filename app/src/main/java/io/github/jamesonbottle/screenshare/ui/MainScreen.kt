package io.github.jamesonbottle.screenshare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jamesonbottle.screenshare.R
import io.github.jamesonbottle.screenshare.encode.AudioCodec
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.StreamSettings
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import io.github.jamesonbottle.screenshare.net.FoundPc
import io.github.jamesonbottle.screenshare.session.SessionState
import io.github.jamesonbottle.screenshare.stats.VideoStats

@Composable
fun MainScreen(
    state: SessionState,
    stats: VideoStats?,
    pcs: List<FoundPc>,
    onStart: (String, Int) -> Unit,
    onStop: () -> Unit,
    inputServiceOn: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    encrypted: Boolean,
    onEncrypted: (Boolean) -> Unit,
    onConfirmUnencrypted: (String, Int) -> Unit,
    onCancelUnencrypted: () -> Unit,
    settings: StreamSettings,
    config: EncoderConfig,
    hevcAvailable: Boolean,
    onSettings: (StreamSettings) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            is SessionState.Idle, is SessionState.Error -> {
                Text(stringResource(if (pcs.isEmpty()) R.string.searching else R.string.pcs_found))
                pcs.forEach { pc ->
                    OutlinedButton(
                        onClick = { onStart(pc.host, pc.port) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(pc.name) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.encrypted_switch))
                    Switch(checked = encrypted, onCheckedChange = onEncrypted)
                }
                SettingsSection(settings, config, hevcAvailable, onSettings)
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
        InputServiceSection(inputServiceOn, onOpenAccessibilitySettings)
        if (state !is SessionState.Idle && state !is SessionState.Error &&
            state !is SessionState.ConfirmUnencrypted
        ) {
            Button(onClick = onStop) { Text(stringResource(R.string.stop)) }
        }
    }
}

// Only on the idle screen, so nothing changes during a session.
@Composable
private fun SettingsSection(
    settings: StreamSettings,
    config: EncoderConfig,
    hevcAvailable: Boolean,
    onSettings: (StreamSettings) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SideField(settings.width, R.string.width_label, Modifier.weight(1f)) {
            onSettings(settings.copy(width = it))
        }
        SideField(settings.height, R.string.height_label, Modifier.weight(1f)) {
            onSettings(settings.copy(height = it))
        }
    }
    OutlinedTextField(
        value = settings.bitrateMbps,
        onValueChange = { text ->
            onSettings(settings.copy(bitrateMbps = text.filter { it in "0123456789.," }.take(5)))
        },
        label = { Text(stringResource(R.string.bitrate_label)) },
        placeholder = { Text(stringResource(R.string.automatic)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
    CodecMenu(
        title = R.string.video_codec_choice,
        choices = VideoCodec.entries,
        selected = settings.videoCodec,
        label = { it.label },
        enabled = { it != VideoCodec.HEVC || hevcAvailable },
        onSelect = { onSettings(settings.copy(videoCodec = it)) },
    )
    if (!hevcAvailable) {
        Text(stringResource(R.string.hevc_unavailable), style = MaterialTheme.typography.bodySmall)
    }
    CodecMenu(
        title = R.string.audio_codec_choice,
        choices = AudioCodec.entries,
        selected = settings.audioCodec,
        label = { it.label },
        onSelect = { onSettings(settings.copy(audioCodec = it)) },
    )
    OutlinedTextField(
        value = settings.audioKbps,
        onValueChange = { text -> onSettings(settings.copy(audioKbps = text.filter { it in '0'..'9' }.take(3))) },
        label = { Text(stringResource(R.string.audio_bitrate_label)) },
        placeholder = { Text(stringResource(R.string.automatic)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    SingleChoiceSegmentedButtonRow {
        StreamSettings.FPS_CHOICES.forEachIndexed { index, fps ->
            SegmentedButton(
                selected = settings.fps == fps,
                onClick = { onSettings(settings.copy(fps = fps)) },
                shape = SegmentedButtonDefaults.itemShape(index, StreamSettings.FPS_CHOICES.size),
            ) { Text(stringResource(R.string.fps_choice, fps)) }
        }
    }
    val offersHevc = settings.videoCodec == VideoCodec.HEVC && hevcAvailable
    Text(
        stringResource(
            R.string.will_send,
            config.width,
            config.height,
            config.fps,
            config.bitrate / 1e6,
            if (offersHevc) stringResource(R.string.will_send_hevc) else VideoCodec.H264.label,
        ),
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        stringResource(R.string.will_send_audio, settings.audioCodec.label, AudioConfig.from(settings).bitrate / 1000),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun <T> CodecMenu(
    title: Int,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    enabled: (T) -> Boolean = { true },
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(title, label(selected)))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(label(choice)) },
                    enabled = enabled(choice),
                    onClick = {
                        onSelect(choice)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun SideField(value: String, label: Int, modifier: Modifier, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValue(text.filter { it in '0'..'9' }.take(4)) },
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(R.string.automatic)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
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
            Text(stringResource(R.string.stats_encoder, encoder.codec.label, encoder.name, kind), style = style)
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

// PC control is switched on at the PC; the phone only says whether its service can perform it.
@Composable
private fun InputServiceSection(inputServiceOn: Boolean, onOpenAccessibilitySettings: () -> Unit) {
    Text(stringResource(if (inputServiceOn) R.string.input_service_on else R.string.input_service_off))
    if (!inputServiceOn) {
        OutlinedButton(onClick = onOpenAccessibilitySettings) {
            Text(stringResource(R.string.input_open_settings))
        }
    }
}
