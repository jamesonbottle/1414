package io.github.jamesonbottle.screenshare.encode

import android.content.Context

// StreamSettings kept across app starts.
class SettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("stream", Context.MODE_PRIVATE)

    fun load(): StreamSettings {
        val defaults = StreamSettings()
        return StreamSettings(
            longSide = preferences.getString(LONG_SIDE, null) ?: defaults.longSide,
            bitrateMbps = preferences.getString(BITRATE, null) ?: defaults.bitrateMbps,
            fps = preferences.getInt(FPS, defaults.fps).takeIf { it in StreamSettings.FPS_CHOICES } ?: defaults.fps,
        )
    }

    fun save(settings: StreamSettings) {
        preferences.edit()
            .putString(LONG_SIDE, settings.longSide)
            .putString(BITRATE, settings.bitrateMbps)
            .putInt(FPS, settings.fps)
            .apply()
    }

    private companion object {
        const val LONG_SIDE = "long_side"
        const val BITRATE = "bitrate_mbps"
        const val FPS = "fps"
    }
}
