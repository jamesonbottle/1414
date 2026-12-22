package io.github.jamesonbottle.screenshare.capture

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import io.github.jamesonbottle.screenshare.encode.AudioConfig

// An AudioRecord of what other apps play, through the session's projection. Apps that forbid capture stay silent.
// The caller has checked RECORD_AUDIO: an AudioConfig exists only when it is granted.
@SuppressLint("MissingPermission")
fun playbackRecord(projection: MediaProjection, config: AudioConfig): AudioRecord {
    val capture = AudioPlaybackCaptureConfiguration.Builder(projection)
        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
        .addMatchingUsage(AudioAttributes.USAGE_GAME)
        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
        .build()
    val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(config.sampleRate)
        .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
        .build()
    val minimum = AudioRecord.getMinBufferSize(
        config.sampleRate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT,
    )
    return AudioRecord.Builder()
        .setAudioFormat(format)
        .setBufferSizeInBytes(maxOf(minimum, 4096) * 4)
        .setAudioPlaybackCaptureConfig(capture)
        .build()
}
