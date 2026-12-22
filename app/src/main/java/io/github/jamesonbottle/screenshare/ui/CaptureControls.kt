package io.github.jamesonbottle.screenshare.ui

import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jamesonbottle.screenshare.R
import io.github.jamesonbottle.screenshare.encode.CaptureSettings
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.Resolution
import io.github.jamesonbottle.screenshare.encode.encoderLists
import kotlin.math.abs

// Frame rate, resolution and bitrate for the next session, with what they come to on this display.
@Composable
fun CaptureControls(settings: CaptureSettings, onSettings: (CaptureSettings) -> Unit) {
    val context = LocalContext.current
    val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    val config = EncoderConfig.forDisplay(bounds.width(), bounds.height(), settings)
    val listed = remember(config) { encoderLists(config) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.fps_title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaptureSettings.FPS_CHOICES.forEach { fps ->
                FilterChip(
                    selected = settings.fps == fps,
                    onClick = { onSettings(settings.copy(fps = fps)) },
                    label = { Text(stringResource(R.string.fps_choice, fps)) },
                )
            }
        }
        Text(stringResource(R.string.resolution_title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Resolution.entries.forEach { resolution ->
                FilterChip(
                    selected = settings.resolution == resolution,
                    onClick = { onSettings(settings.copy(resolution = resolution)) },
                    label = {
                        Text(
                            resolution.longSide?.toString() ?: stringResource(
                                if (resolution == Resolution.CUSTOM) R.string.resolution_custom
                                else R.string.resolution_native,
                            ),
                        )
                    },
                )
            }
        }
        if (settings.resolution == Resolution.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideField(R.string.width_label, settings.widthText, Modifier.weight(1f)) {
                    onSettings(settings.copy(widthText = it))
                }
                SideField(R.string.height_label, settings.heightText, Modifier.weight(1f)) {
                    onSettings(settings.copy(heightText = it))
                }
            }
            val screenShape = bounds.width().toFloat() / bounds.height()
            if (settings.customSize == null) {
                Text(
                    stringResource(R.string.size_invalid, CaptureSettings.MIN_SIDE, CaptureSettings.MAX_SIDE),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else if (abs(config.width.toFloat() / config.height - screenShape) > 0.02f) {
                Text(stringResource(R.string.size_bars), style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(
            value = settings.bitrateText,
            onValueChange = { onSettings(settings.copy(bitrateText = it)) },
            label = { Text(stringResource(R.string.bitrate_label)) },
            supportingText = {
                if (!settings.bitrateValid) {
                    Text(
                        stringResource(
                            R.string.bitrate_invalid,
                            CaptureSettings.MIN_MBIT,
                            CaptureSettings.MAX_MBIT,
                        ),
                    )
                }
            },
            isError = !settings.bitrateValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.capture_summary, config.width, config.height, config.fps, config.bitrate / 1e6),
            style = MaterialTheme.typography.bodySmall,
        )
        if (!listed) {
            Text(
                stringResource(R.string.capture_unlisted),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SideField(label: Int, value: String, modifier: Modifier, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}
