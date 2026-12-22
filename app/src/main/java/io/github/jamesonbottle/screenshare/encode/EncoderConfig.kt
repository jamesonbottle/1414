package io.github.jamesonbottle.screenshare.encode

// Fixed for the whole session; the same size and fps go into Hello.
data class EncoderConfig(val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    companion object {
        private const val AUTO_LONG_SIDE = 1920
        private const val MIN_LONG_SIDE = 320
        private const val ALIGNMENT = 16 // accepted by every hardware H.264 encoder
        private const val BITS_PER_PIXEL = 0.15
        private const val MIN_AUTO_BITRATE = 2_000_000
        private const val MAX_AUTO_BITRATE = 12_000_000
        private const val MIN_MBPS = 1.0
        private const val MAX_MBPS = 50.0

        // Keeps the display's shape and never scales up. Values out of range are pulled into it.
        fun forDisplay(width: Int, height: Int, settings: StreamSettings = StreamSettings()): EncoderConfig {
            val displayLong = maxOf(width, height)
            val long = (settings.longSide.toIntOrNull()?.coerceAtLeast(MIN_LONG_SIDE) ?: AUTO_LONG_SIDE)
                .coerceAtMost(displayLong)
            fun side(pixels: Int) =
                maxOf(ALIGNMENT, (pixels.toLong() * long / displayLong).toInt() / ALIGNMENT * ALIGNMENT)
            val w = side(width)
            val h = side(height)
            val chosen = settings.bitrateMbps.replace(',', '.').toDoubleOrNull()
            val bitrate = if (chosen != null) {
                (chosen.coerceIn(MIN_MBPS, MAX_MBPS) * 1_000_000).toInt()
            } else {
                (w * h * settings.fps * BITS_PER_PIXEL).toInt().coerceIn(MIN_AUTO_BITRATE, MAX_AUTO_BITRATE)
            }
            return EncoderConfig(w, h, settings.fps, bitrate)
        }
    }
}
