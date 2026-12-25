package io.github.jamesonbottle.screenshare.encode

import android.content.Context

// StreamSettings kept across app starts.
class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("stream", Context.MODE_PRIVATE)

    fun load(): StreamSettings {
        val defaults = StreamSettings.INITIAL
        return StreamSettings(
            width = preferences.getString(WIDTH, null) ?: defaults.width,
            height = preferences.getString(HEIGHT, null) ?: defaults.height,
            bitrateMbps = preferences.getString(BITRATE, null) ?: defaults.bitrateMbps,
            fps = preferences.getInt(FPS, defaults.fps).takeIf { it in StreamSettings.FPS_CHOICES } ?: defaults.fps,
            videoCodec = VideoCodec.fromWireName(preferences.getString(VIDEO_CODEC, null)) ?: defaults.videoCodec,
            audioKbps = preferences.getString(AUDIO, null) ?: defaults.audioKbps,
            audioCodec = AudioCodec.fromWireName(preferences.getString(CODEC, null)) ?: defaults.audioCodec,
        )
    }

    fun save(settings: StreamSettings) {
        preferences.edit()
            .putString(WIDTH, settings.width)
            .putString(HEIGHT, settings.height)
            .putString(BITRATE, settings.bitrateMbps)
            .putInt(FPS, settings.fps)
            .putString(VIDEO_CODEC, settings.videoCodec.wireName)
            .putString(AUDIO, settings.audioKbps)
            .putString(CODEC, settings.audioCodec.wireName)
            .apply()
    }

    private companion object {
        const val WIDTH = "width"
        const val HEIGHT = "height"
        const val BITRATE = "bitrate_mbps"
        const val FPS = "fps"
        const val VIDEO_CODEC = "video_codec"
        const val AUDIO = "audio_kbps"
        const val CODEC = "audio_codec"
    }
}
