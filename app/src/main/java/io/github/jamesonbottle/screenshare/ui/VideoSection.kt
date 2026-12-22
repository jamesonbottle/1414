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
import io.github.jamesonbottle.screenshare.encode.DeviceEncoder
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import io.github.jamesonbottle.screenshare.encode.planVideo
import kotlin.math.abs

// Frame rate, resolution and bitrate for the next session, and what they come to on this display.
@Composable
fun VideoSection(form: VideoForm, onForm: (VideoForm) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.fps_title), style = MaterialTheme.typography.titleSmall)
        Chips(VideoForm.FPS_CHOICES, form.fps, { stringResource(R.string.fps_choice, it) }) {
            onForm(form.copy(fps = it))
        }
        Text(stringResource(R.string.resolution_title), style = MaterialTheme.typography.titleSmall)
        Chips(SizeOption.entries, form.size, { sizeLabel(it) }) { onForm(form.copy(size = it)) }
        if (form.size == SizeOption.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(R.string.width_label, form.width, form.sizeError, KeyboardType.Number, Modifier.weight(1f)) {
                    onForm(form.copy(width = it))
                }
                NumberField(R.string.height_label, form.height, form.sizeError, KeyboardType.Number, Modifier.weight(1f)) {
                    onForm(form.copy(height = it))
                }
            }
            if (form.sizeError) Problem(stringResource(R.string.size_invalid, VideoForm.MIN_SIDE, VideoForm.MAX_SIDE))
        }
        NumberField(
            R.string.bitrate_label,
            form.bitrate,
            form.bitrateError,
            KeyboardType.Decimal,
            Modifier.fillMaxWidth(),
        ) { onForm(form.copy(bitrate = it)) }
        if (form.bitrateError) {
            Problem(stringResource(R.string.bitrate_invalid, VideoForm.MIN_MBIT, VideoForm.MAX_MBIT))
        }
        Outcome(form)
    }
}

// The size, rate and bitrate the session will ask the encoder for; nothing while a field is wrong.
@Composable
private fun Outcome(form: VideoForm) {
    val choice = form.choice() ?: return
    val context = LocalContext.current
    val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    val config: EncoderConfig = planVideo(screen.width(), screen.height(), choice, DeviceEncoder.sizeStep)
    val listed = remember(config) { DeviceEncoder.lists(config) }

    Text(
        stringResource(R.string.capture_summary, config.width, config.height, config.fps, config.bitrate / 1e6),
        style = MaterialTheme.typography.bodySmall,
    )
    val shapeDifference = abs(config.width.toFloat() / config.height - screen.width().toFloat() / screen.height())
    if (form.size == SizeOption.CUSTOM && shapeDifference > 0.02f) {
        Text(stringResource(R.string.size_bars), style = MaterialTheme.typography.bodySmall)
    }
    if (!listed) Problem(stringResource(R.string.capture_unlisted))
}

@Composable
private fun sizeLabel(option: SizeOption): String = option.longSide?.toString()
    ?: stringResource(if (option == SizeOption.CUSTOM) R.string.resolution_custom else R.string.resolution_native)

@Composable
private fun <T> Chips(options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onPick(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
private fun NumberField(
    label: Int,
    value: String,
    error: Boolean,
    keyboard: KeyboardType,
    modifier: Modifier,
    onValue: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(stringResource(label)) },
        isError = error,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier,
    )
}

@Composable
private fun Problem(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
