package io.github.jamesonbottle.screenshare.encode

// Fixed for the whole session; the same size and fps go into Hello.
data class EncoderConfig(val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    companion object {
        private const val ALIGNMENT = 16 // accepted by every hardware H.264 encoder
        private const val BITS_PER_PIXEL = 0.15
        private const val MIN_BITRATE = 2_000_000
        private const val MAX_BITRATE_30 = 12_000_000
        private const val MAX_BITRATE_60 = 20_000_000

        // Presets keep the display's shape and scale it down to the long side, never up.
        // CUSTOM is taken as typed (made even, so that 1080 stays 1080); unusable text means 1920.
        fun forDisplay(width: Int, height: Int, settings: CaptureSettings = CaptureSettings()): EncoderConfig {
            val custom = settings.customSize.takeIf { settings.resolution == Resolution.CUSTOM }
            val longSide = when (settings.resolution) {
                Resolution.NATIVE -> maxOf(width, height)
                else -> settings.resolution.longSide ?: Resolution.P1920.longSide!!
            }
            val scale = minOf(1.0, longSide.toDouble() / maxOf(width, height))
            fun side(pixels: Int) = maxOf(ALIGNMENT, (pixels * scale).toInt() / ALIGNMENT * ALIGNMENT)
            val w = custom?.let { it.first / 2 * 2 } ?: side(width)
            val h = custom?.let { it.second / 2 * 2 } ?: side(height)
            val max = if (settings.fps > 30) MAX_BITRATE_60 else MAX_BITRATE_30
            val automatic = (w.toLong() * h * settings.fps * BITS_PER_PIXEL).toLong()
                .coerceIn(MIN_BITRATE.toLong(), max.toLong()).toInt()
            return EncoderConfig(w, h, settings.fps, settings.bitrate ?: automatic)
        }
    }
}
