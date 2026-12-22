package io.github.jamesonbottle.screenshare.encode

// Fixed for the whole session; the same values go into Hello. Sample rate and channels are not a choice.
data class AudioConfig(val bitrate: Int, val codec: AudioCodec = AudioCodec.AAC) {
    val sampleRate: Int get() = SAMPLE_RATE
    val channels: Int get() = CHANNELS

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        const val MIN_KBPS = 64
        const val MAX_KBPS = 320
        private const val AUTO_KBPS = 128

        // Empty = automatic. A chosen value out of range is pulled into it.
        fun from(settings: StreamSettings): AudioConfig {
            val kbps = settings.audioKbps.toIntOrNull() ?: AUTO_KBPS
            return AudioConfig(kbps.coerceIn(MIN_KBPS, MAX_KBPS) * 1000, settings.audioCodec)
        }
    }
}
