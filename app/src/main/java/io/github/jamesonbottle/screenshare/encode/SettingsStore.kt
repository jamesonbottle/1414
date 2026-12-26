package io.github.jamesonbottle.screenshare.encode

import android.content.Context

// StreamSettings kept across app starts.
class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("stream", Context.MODE_PRIVATE)

    fun load(): StreamSettings {
        val defaults = StreamSettings()
        return StreamSettings(
            width = preferences.getString(WIDTH, null) ?: defaults.width,
            height = preferences.getString(HEIGHT, null) ?: defaults.height,
            bitrateMbps = preferences.getString(BITRATE, null) ?: defaults.bitrateMbps,
            fps = preferences.getInt(FPS, defaults.fps).takeIf { it in StreamSettings.FPS_CHOICES } ?: defaults.fps,
            audioKbps = preferences.getString(AUDIO_BITRATE, null) ?: defaults.audioKbps,
            audioCodec = AudioCodec.fromWireName(preferences.getString(AUDIO_CODEC, null)) ?: defaults.audioCodec,
            videoCodec = VideoCodec.fromName(preferences.getString(VIDEO_CODEC, null)) ?: defaults.videoCodec,
        )
    }

    fun save(settings: StreamSettings) {
        preferences.edit()
            .putString(WIDTH, settings.width)
            .putString(HEIGHT, settings.height)
            .putString(BITRATE, settings.bitrateMbps)
            .putInt(FPS, settings.fps)
            .putString(AUDIO_BITRATE, settings.audioKbps)
            .putString(AUDIO_CODEC, settings.audioCodec.wireName)
            .putString(VIDEO_CODEC, settings.videoCodec.name)
            .apply()
    }

    private companion object {
        const val WIDTH = "width"
        const val HEIGHT = "height"
        const val BITRATE = "bitrate_mbps"
        const val FPS = "fps"
        const val AUDIO_BITRATE = "audio_kbps"
        const val AUDIO_CODEC = "audio_codec"
        const val VIDEO_CODEC = "video_codec"
    }
}
